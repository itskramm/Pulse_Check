import { defineRailway, project, service } from "railway/iac";
// This repository manages only its own resources in the environment. Other
// repositories export their own partial name.
// See https://docs.railway.com/infrastructure-as-code#multi-repo-projects
export const partial = "Pulse_Check";
export default defineRailway(() => {
  const Pulse_Check = service("Pulse_Check", {
    build: { buildEnvironment: "V3", builder: "DOCKERFILE", dockerfilePath: "Dockerfile" },
    healthcheck: "/health",
    healthcheckTimeout: 60,
    replicas: { "iad": 1 },
    networking: { privateNetworkEndpoint: "pulsecheck" },
  });

  return project("sincere-art", {
    variables: { managed: false },
    resources: [Pulse_Check],
  });
});
