# Repository Guidelines

## Project Structure & Module Organization

This repository contains a Spring Boot backend and Vue 3 frontends. Backend code lives in `bite-oj/`, a Maven multi-module project with shared libraries in `oj-common/`, API contracts in `oj-api/`, the gateway in `oj-gateway/`, and services under `oj-modules/` such as `oj-system`, `oj-judge`, `oj-job`, and `oj-friend`. Deployment files are under `bite-oj/deploy/`.

Frontend apps are split by audience: `oj-fe-b/` is the admin UI, and `oj-fe-c/` is the user UI. Each app keeps Vue source in `src/`, UI in `src/components/`, pages in `src/views/`, API clients in `src/apis/`, and assets in `src/assets/`.

## Build, Test, and Development Commands

- `cd bite-oj && mvn clean package`: build backend modules.
- `cd bite-oj && mvn test`: run backend tests.
- `cd bite-oj && mvn -pl oj-gateway -am spring-boot:run`: run the gateway.
- `cd oj-fe-b && npm install && npm run dev`: install and start the admin UI.
- `cd oj-fe-c && npm install && npm run dev`: install and start the user UI.
- `npm run build`: build the current frontend app.
- `npm run preview`: preview a built frontend bundle.

## Coding Style & Naming Conventions

Use Java 17 for backend modules. Keep packages under `com.bite`, follow Spring conventions for controllers, services, mappers, entities, and config, and prefer names such as `QuestionController` or `UserExeResult`. Use 4-space indentation in Java.

Frontend code uses Vue 3 single-file components, Vite, Element Plus, Axios, and SCSS. Name components and views in `PascalCase.vue`, JavaScript modules in lower camel case, and API wrappers in `src/apis/`. Use 2-space indentation in Vue, JS, and SCSS.

## Testing Guidelines

Place backend tests in each module under `src/test/java`, with names ending in `Test` or `Tests`. Focus on service logic, mappers, and gateway/security rules. Run them from `bite-oj/` with `mvn test`.

No frontend test runner is currently configured. For UI changes, run `npm run build` in the affected frontend and manually check the touched route.

## Commit & Pull Request Guidelines

Current history uses short Chinese summaries such as `oj平台`; keep commits concise, for example `修复判题结果展示`. Pull requests should describe the change, list affected modules, include verification commands, link issues, and attach screenshots for UI updates.

## Security & Configuration Tips

Do not commit real credentials or environment-specific secrets in `bootstrap.yml`, Docker Compose files, or deployment scripts. Keep local overrides out of source control, and document required values for new services or integrations.
