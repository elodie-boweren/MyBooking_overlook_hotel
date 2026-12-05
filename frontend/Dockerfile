# ==============================================================================
# MyBooking Next.js OIDC BFF — Multi-Stage Production Dockerfile
# Pinned Node 20 Alpine | Standalone Output | Non-Root User (CICD-010)
# Build context: frontend/ (docker build -f frontend/Dockerfile frontend)
# ==============================================================================
FROM node:20.19.0-alpine3.21 AS deps

WORKDIR /app

COPY package.json package-lock.json ./
RUN npm ci

FROM node:20.19.0-alpine3.21 AS builder

WORKDIR /app
ENV NEXT_TELEMETRY_DISABLED=1

COPY --from=deps /app/node_modules ./node_modules
COPY . .
RUN npm run build

FROM node:20.19.0-alpine3.21 AS runtime

WORKDIR /app
ENV NODE_ENV=production
ENV NEXT_TELEMETRY_DISABLED=1
ENV HOSTNAME=0.0.0.0
ENV PORT=3000

RUN apk upgrade --no-cache \
  && rm -rf /usr/local/lib/node_modules /opt/yarn* /usr/local/bin/npm /usr/local/bin/npx /usr/local/bin/yarn /usr/local/bin/yarnpkg /usr/local/bin/corepack \
  && addgroup -S nodejs && adduser -S nextjs -G nodejs

COPY --from=builder --chown=nextjs:nodejs /app/public ./public
COPY --from=builder --chown=nextjs:nodejs /app/.next/standalone ./
COPY --from=builder --chown=nextjs:nodejs /app/.next/static ./.next/static

USER nextjs

EXPOSE 3000

HEALTHCHECK --interval=10s --timeout=5s --start-period=15s --retries=10 \
  CMD wget -q -T 3 -O /dev/null http://127.0.0.1:3000/api/auth/session

CMD ["node", "server.js"]
