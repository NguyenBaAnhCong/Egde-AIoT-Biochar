// Gọi REST /api/v1/ota (IOtaPackageRest, IOtaDeploymentRest). `http` là hàm api() của app.js.
export function createOtaApi(http) {
  const id = encodeURIComponent;
  return {
    getPackages: () => http('/ota/packages'),
    getKpis: () => http('/ota/kpis'),
    createPackage: (body) => http('/ota/packages', { method: 'POST', body }),
    releasePackage: (packageId) => http(`/ota/packages/${id(packageId)}/release`, { method: 'POST' }),
    revokePackage: (packageId) => http(`/ota/packages/${id(packageId)}/revoke`, { method: 'POST' }),
    getDeployments: () => http('/ota/deployments'),
    getDeployment: (deploymentId) => http(`/ota/deployments/${id(deploymentId)}`),
    createDeployment: (body) => http('/ota/deployments', { method: 'POST', body }),
    rollback: (deploymentId, reason) => http(`/ota/deployments/${id(deploymentId)}/rollback`, {
      method: 'POST', body: { reason },
    }),
  };
}
