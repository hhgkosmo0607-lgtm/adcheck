# 화면 배포 이미지: Next.js standalone (server.js) + 루트가 아닌 사용자
# 빌드 (NEXT_PUBLIC_* 는 빌드할 때 화면 코드에 박힌다. 바꾸려면 이미지를 다시 만든다):
#   docker build -t adcheck-web \
#     --build-arg NEXT_PUBLIC_API_URL=https://api.example.com \
#     --build-arg NEXT_PUBLIC_SUPABASE_URL=https://<프로젝트 ID>.supabase.co \
#     --build-arg NEXT_PUBLIC_SUPABASE_ANON_KEY=<anon 키> web
# 값이 비었거나 localhost면 빌드가 이유를 말하고 실패한다 (build-env.ts). 확인용으로 넘기는 인자는 일부러 받지 않는다. 실행: docker run -p 3000:3000 adcheck-web
# 자세한 순서: docs/deploy.md

FROM node:24-slim AS deps
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci

FROM node:24-slim AS build
WORKDIR /app
ARG NEXT_PUBLIC_API_URL
ARG NEXT_PUBLIC_SUPABASE_URL
ARG NEXT_PUBLIC_SUPABASE_ANON_KEY
ENV NEXT_PUBLIC_API_URL=$NEXT_PUBLIC_API_URL \
    NEXT_PUBLIC_SUPABASE_URL=$NEXT_PUBLIC_SUPABASE_URL \
    NEXT_PUBLIC_SUPABASE_ANON_KEY=$NEXT_PUBLIC_SUPABASE_ANON_KEY \
    NEXT_TELEMETRY_DISABLED=1
COPY --from=deps /app/node_modules ./node_modules
COPY . .
RUN npm run build

FROM node:24-slim AS run
WORKDIR /app
ENV NODE_ENV=production \
    NEXT_TELEMETRY_DISABLED=1 \
    PORT=3000 \
    HOSTNAME=0.0.0.0
# standalone은 public·.next/static을 따로 복사해야 server.js가 내보낸다
COPY --from=build --chown=node:node /app/.next/standalone ./
COPY --from=build --chown=node:node /app/.next/static ./.next/static
COPY --from=build --chown=node:node /app/public ./public
# node 이미지에 들어 있는 루트가 아닌 사용자
USER node
EXPOSE 3000
CMD ["node", "server.js"]
