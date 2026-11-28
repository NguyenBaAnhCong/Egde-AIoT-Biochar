import assert from 'node:assert/strict';
import test from 'node:test';
import { artifactUrl, compatible, meetsMinimum } from '../src/ota-agent.js';

test('maps an S3 artifact URI through the configured artifact base URL', () => {
  assert.equal(
    artifactUrl('s3://ota/models/soil-health.tflite', 'https://cdn.example/artifacts/').href,
    'https://cdn.example/artifacts/ota/models/soil-health.tflite',
  );
});

test('accepts a gateway hardware model with a compatible expansion', () => {
  assert.equal(compatible('Raspberry Pi 5 + RAK2287', ['Raspberry Pi 5']), true);
  assert.equal(compatible('ESP32-S3', ['Raspberry Pi 5']), false);
});

test('compares minimum firmware versions numerically and rejects malformed versions', () => {
  assert.equal(meetsMinimum('1.10.0', '1.2.0'), true);
  assert.equal(meetsMinimum('1.0', '1.0.1'), false);
  assert.equal(meetsMinimum('development', '1.0.0'), false);
});
