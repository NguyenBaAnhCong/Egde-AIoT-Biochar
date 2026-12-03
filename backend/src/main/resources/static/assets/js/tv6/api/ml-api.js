// Gọi REST /api/v1/ml (IModelRest, IInferenceRest). `http` là hàm api() của app.js.
export function createMlApi(http) {
  const id = encodeURIComponent;
  return {
    getModels: () => http('/ml/models'),
    getModel: (modelId) => http(`/ml/models/${id(modelId)}`),
    createModel: (body) => http('/ml/models', { method: 'POST', body }),
    createVersion: (modelId, body) => http(`/ml/models/${id(modelId)}/versions`, { method: 'POST', body }),
    saveMetrics: (versionId, metrics) => http(`/ml/versions/${id(versionId)}/metrics`, {
      method: 'POST', body: { metrics },
    }),
    getAcceptance: (versionId) => http(`/ml/versions/${id(versionId)}/acceptance`),
    approveVersion: (versionId) => http(`/ml/versions/${id(versionId)}/approve`, { method: 'POST' }),
    getInferenceResults: (limit = 50) => http(`/ml/inference-results?limit=${limit}`),
  };
}
