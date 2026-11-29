import { createHash } from 'node:crypto';
import { createWriteStream } from 'node:fs';
import { mkdir, readFile, rename, rm, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { Readable, Transform } from 'node:stream';
import { pipeline } from 'node:stream/promises';

export function artifactUrl(uri, artifactBaseUrl) {
  const parsed = new URL(uri);
  if (parsed.protocol === 'https:' || parsed.protocol === 'http:') return parsed;
  if (parsed.protocol === 's3:' && artifactBaseUrl) {
    const objectKey = `${parsed.hostname}${parsed.pathname}`.replace(/^\/+/, '');
    const encodedKey = objectKey.split('/').map(encodeURIComponent).join('/');
    const base = artifactBaseUrl.endsWith('/') ? artifactBaseUrl : `${artifactBaseUrl}/`;
    return new URL(encodedKey, base);
  }
  throw new Error('Artifact URI cần là HTTP(S), hoặc s3:// với OTA_ARTIFACT_BASE_URL đã cấu hình.');
}

export function compatible(hardware, accepted) {
  if (!hardware || !Array.isArray(accepted)) return false;
  const actual = hardware.trim().toLowerCase();
  return accepted.some((value) => {
    const target = String(value).trim().toLowerCase();
    return actual === target || actual.startsWith(`${target} +`);
  });
}

function versionParts(value) {
  if (!/^\d+(\.\d+){0,3}$/.test(String(value ?? ''))) return null;
  return String(value).split('.').map(Number);
}

export function meetsMinimum(current, minimum) {
  if (!minimum) return true;
  const currentParts = versionParts(current);
  const minimumParts = versionParts(minimum);
  if (!currentParts || !minimumParts) return false;
  for (let index = 0; index < Math.max(currentParts.length, minimumParts.length); index += 1) {
    const currentPart = currentParts[index] || 0;
    const minimumPart = minimumParts[index] || 0;
    if (currentPart !== minimumPart) return currentPart > minimumPart;
  }
  return true;
}

function safePart(value) {
  return String(value).replace(/[^A-Za-z0-9._-]/g, '_');
}

export function startOtaAgent({
  apiUrl,
  apiKey,
  gatewayCode,
  downloadDirectory = './ota-artifacts',
  artifactBaseUrl = '',
  pollIntervalMs = 30000,
  downloadTimeoutMs = 120000,
}) {
  const apiRoot = apiUrl.replace(/\/$/, '');
  const baseDirectory = path.resolve(downloadDirectory);

  async function request(endpoint, options = {}) {
    const response = await fetch(`${apiRoot}${endpoint}`, {
      ...options,
      headers: {
        'content-type': 'application/json',
        'x-api-key': apiKey,
        ...options.headers,
      },
    });
    const text = await response.text();
    let payload;
    try {
      payload = text ? JSON.parse(text) : null;
    } catch (error) {
      throw new Error(`Backend trả về JSON không hợp lệ (HTTP ${response.status}).`, { cause: error });
    }
    if (!response.ok) {
      throw new Error(`HTTP ${response.status}: ${payload?.error?.message || text || 'lỗi backend'}`);
    }
    return payload?.data;
  }

  async function update(deploymentId, body) {
    return request(`/ota/agent/deployments/${encodeURIComponent(deploymentId)}`, {
      method: 'PATCH',
      body: JSON.stringify(body),
    });
  }

  async function downloadAndVerify(deployment, onProgress = null) {
    const artifact = deployment;
    if (!/^[a-f0-9]{64}$/i.test(artifact.sha256)) {
      throw new Error('SHA-256 trên registry không đúng định dạng.');
    }
    const expectedSize = Number(artifact.size_bytes);
    if (!Number.isSafeInteger(expectedSize) || expectedSize <= 0) {
      throw new Error('Kích thước artifact không hợp lệ.');
    }

    await mkdir(baseDirectory, { recursive: true });
    const partPath = path.join(baseDirectory, `${safePart(artifact.package_code)}.part`);
    const url = artifactUrl(artifact.artifact_uri, artifactBaseUrl);
    const response = await fetch(url, { signal: AbortSignal.timeout(downloadTimeoutMs) });
    if (!response.ok || !response.body) {
      throw new Error(`Tải artifact thất bại (HTTP ${response.status}).`);
    }

    const hash = createHash('sha256');
    let receivedBytes = 0;
    let reportedProgress = 5;
    const verifier = new Transform({
      transform(chunk, encoding, callback) {
        receivedBytes += chunk.length;
        if (receivedBytes > expectedSize) {
          callback(new Error('Artifact vượt quá size_bytes đã đăng ký.'));
          return;
        }
        hash.update(chunk);
        const progress = Math.min(85, 5 + Math.floor((receivedBytes / expectedSize) * 80));
        if (onProgress && progress >= reportedProgress + 10) {
          reportedProgress = Math.floor(progress / 10) * 10;
          Promise.resolve(onProgress(reportedProgress))
            .then(() => callback(null, chunk), callback);
        } else {
          callback(null, chunk);
        }
      },
    });
    await rm(partPath, { force: true });
    try {
      await pipeline(Readable.fromWeb(response.body), verifier, createWriteStream(partPath));
    } catch (error) {
      await rm(partPath, { force: true });
      throw error;
    }
    if (receivedBytes !== expectedSize) {
      await rm(partPath, { force: true });
      throw new Error(`Kích thước artifact không khớp (${receivedBytes}/${expectedSize} bytes).`);
    }
    const actualHash = hash.digest('hex');
    if (actualHash.toLowerCase() !== artifact.sha256.toLowerCase()) {
      await rm(partPath, { force: true });
      throw new Error('SHA-256 artifact không khớp.');
    }
    return { partPath, sha256: actualHash };
  }

  async function activateLocally(artifact, partPath) {
    const artifactName = `${safePart(artifact.package_code)}-${safePart(artifact.version)}.artifact`;
    const artifactPath = path.join(baseDirectory, artifactName);
    const activePath = path.join(baseDirectory, `${safePart(gatewayCode)}-active.json`);
    const markerTempPath = `${activePath}.part`;
    let previousMarker = null;
    try {
      previousMarker = await readFile(activePath, 'utf8');
    } catch (error) {
      if (error.code !== 'ENOENT') throw error;
    }

    await rm(artifactPath, { force: true });
    await rename(partPath, artifactPath);
    await writeFile(markerTempPath, JSON.stringify({
      package_code: artifact.package_code,
      package_type: artifact.package_type,
      version: artifact.version,
      model_version_id: artifact.model_version_id,
      artifact_path: artifactPath,
      sha256: artifact.sha256,
      activated_at: new Date().toISOString(),
    }, null, 2));
    try {
      await rm(activePath, { force: true });
      await rename(markerTempPath, activePath);
    } catch (error) {
      if (previousMarker !== null) await writeFile(activePath, previousMarker);
      throw error;
    }

    return async () => {
      if (previousMarker === null) {
        await rm(activePath, { force: true });
      } else {
        await writeFile(markerTempPath, previousMarker);
        await rm(activePath, { force: true });
        await rename(markerTempPath, activePath);
      }
    };
  }

  async function processRollback(deployment) {
    try {
      const target = {
        package_code: deployment.previous_package_code,
        package_type: deployment.previous_package_type,
        model_version_id: deployment.previous_model_version_id,
        version: deployment.previous_version,
        artifact_uri: deployment.previous_artifact_uri,
        sha256: deployment.previous_sha256,
        size_bytes: deployment.previous_size_bytes,
        compatible_hardware: deployment.previous_compatible_hardware,
        min_firmware_version: deployment.previous_min_firmware_version,
      };
      const hardware = deployment.node_id ? deployment.mcu_model : deployment.hardware_model;
      const firmware = deployment.node_id ? deployment.node_firmware_version : deployment.firmware_version;
      if (!compatible(hardware, target.compatible_hardware) || !meetsMinimum(firmware, target.min_firmware_version)) {
        throw new Error('Artifact trước đó không tương thích với gateway/node.');
      }

      const { partPath } = await downloadAndVerify(target);
      const restoreLocal = await activateLocally(target, partPath);
      try {
        await request(`/ota/agent/deployments/${encodeURIComponent(deployment.deployment_id)}/rollback-result`, {
          method: 'POST',
          body: JSON.stringify({ success: true, message: 'Đã khôi phục artifact trước đó tại gateway.' }),
        });
      } catch (error) {
        await restoreLocal();
        throw error;
      }
      console.log(`[OTA ${gatewayCode}] Rollback hoàn tất về ${target.package_code}.`);
    } catch (error) {
      console.error(`[OTA ${gatewayCode}] Rollback thất bại: ${error.message}`);
      try {
        await request(`/ota/agent/deployments/${encodeURIComponent(deployment.deployment_id)}/rollback-result`, {
          method: 'POST',
          body: JSON.stringify({ success: false, message: error.message }),
        });
      } catch (reportError) {
        console.error(`[OTA ${gatewayCode}] Không thể ghi nhận kết quả rollback: ${reportError.message}`);
      }
    }
  }

  async function processDeployment(deployment) {
    if (deployment.status === 'ROLLBACK') {
      await processRollback(deployment);
      return;
    }
    const deploymentId = deployment.deployment_id;
    let compatibilityOk = false;
    let integrityOk = null;
    let progressPct = Number(deployment.progress_pct || 0);
    try {
      const hardware = deployment.node_id ? deployment.mcu_model : deployment.hardware_model;
      const firmware = deployment.node_id ? deployment.node_firmware_version : deployment.firmware_version;
      compatibilityOk = compatible(hardware, deployment.compatible_hardware)
        && meetsMinimum(firmware, deployment.min_firmware_version);
      if (!compatibilityOk) {
        throw new Error('Gateway/node không đáp ứng hardware hoặc firmware tối thiểu của gói.');
      }

      const currentProgress = Number(deployment.progress_pct || 0);
      if (deployment.status !== 'VERIFY') {
        progressPct = Math.max(5, currentProgress);
        await update(deploymentId, {
          status: 'DOWNLOADING',
          progress_pct: progressPct,
          compatibility_ok: true,
          message: 'Gateway agent bắt đầu tải artifact.',
        });
      }

      const onProgress = deployment.status === 'VERIFY' ? null : async (progress) => {
        progressPct = Math.max(progressPct, progress);
        await update(deploymentId, {
          status: 'DOWNLOADING',
          progress_pct: progressPct,
          compatibility_ok: true,
          message: `Đang tải artifact (${progressPct}%).`,
        });
      };
      const { partPath, sha256: verifiedSha256 } = await downloadAndVerify(deployment, onProgress);
      integrityOk = true;
      if (deployment.status !== 'VERIFY') {
        progressPct = 95;
        await update(deploymentId, {
          status: 'VERIFY',
          progress_pct: progressPct,
          integrity_ok: true,
          compatibility_ok: true,
          sha256: verifiedSha256,
          message: 'Đã xác minh size và SHA-256.',
        });
      }

      const restoreLocal = await activateLocally(deployment, partPath);
      try {
        await update(deploymentId, {
          status: 'ACTIVE',
          progress_pct: 100,
          integrity_ok: true,
          compatibility_ok: true,
          message: 'Artifact đã xác minh và được kích hoạt trên gateway simulator.',
        });
      } catch (error) {
        await restoreLocal();
        throw error;
      }
      console.log(`[OTA ${gatewayCode}] ${deployment.package_code} đã ACTIVE.`);
    } catch (error) {
      console.error(`[OTA ${gatewayCode}] ${deployment.package_code}: ${error.message}`);
      const integrityFailure = /SHA-256|size_bytes|Kích thước artifact/i.test(error.message);
      if (integrityFailure) integrityOk = false;
      try {
        await update(deploymentId, {
          status: 'FAILED',
          progress_pct: progressPct,
          integrity_ok: integrityOk,
          compatibility_ok: compatibilityOk,
          message: error.message,
        });
      } catch (reportError) {
        console.error(`[OTA ${gatewayCode}] Không thể ghi trạng thái FAILED: ${reportError.message}`);
      }
    }
  }

  async function cycle() {
    try {
      const deployment = await request(`/ota/agent/next?gatewayCode=${encodeURIComponent(gatewayCode)}`);
      if (deployment?.deployment_id) {
        await processDeployment(deployment);
      }
    } catch (error) {
      console.error(`[OTA ${gatewayCode}] Poll thất bại: ${error.message}`);
    }
    setTimeout(cycle, pollIntervalMs);
  }

  console.log(`[OTA ${gatewayCode}] Agent đang polling mỗi ${pollIntervalMs} ms.`);
  cycle();
}
