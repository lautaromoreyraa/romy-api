import { defineRailway, project, service } from "railway/iac";

export const partial = "romy-api";

export default defineRailway(() => {
  const api = service("romy-api", {
    build: { builder: "DOCKERFILE", dockerfilePath: "Dockerfile" },
    healthcheck: "/actuator/health",
    healthcheckTimeout: 180,
    deploy: {
      restartPolicyMaxRetries: 3,
      sleepApplication: true,
    },
  });
  return project("demos", {
    variables: { managed: false },
    resources: [api],
  });
});
