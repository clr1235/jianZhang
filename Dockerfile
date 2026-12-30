FROM node:24.24.0-bookworm-slim AS frontend
WORKDIR /src/frontend
RUN npm install --global pnpm@10.8.0
COPY frontend/package.json frontend/pnpm-lock.yaml frontend/.npmrc ./
RUN pnpm install --frozen-lockfile
COPY frontend/ ./
RUN pnpm build

FROM eclipse-temurin:25-jdk AS backend
WORKDIR /src/backend
COPY backend/ ./
COPY --from=frontend /src/frontend/dist /src/frontend/dist
RUN sh mvnw -B -ntp -Pdeployment -Dmaven.test.skip=true clean package

FROM mcr.microsoft.com/openjdk/jdk:25-distroless@sha256:7b86db30b1b6ff12ce44f4ae943e062c5e4c2f1221bf87cb0b7d9754c3e6e537
WORKDIR /app
COPY --from=backend /src/backend/target/jianzhang.jar ./jianzhang.jar
USER 10001:10001
EXPOSE 18083
ENTRYPOINT ["java","-Xms32m","-Xmx192m","-XX:+UseSerialGC","-XX:ActiveProcessorCount=1","-jar","/app/jianzhang.jar"]
