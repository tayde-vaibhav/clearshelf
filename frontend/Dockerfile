FROM docker.io/library/node:22.24.0-bookworm-slim@sha256:bb1bfa8eeb0ecbb463fc52f1b689d147b73f53cc57ab6cf0d22eb27504e27070 AS build

WORKDIR /build

COPY package.json package-lock.json ./

# Install the exact locked dependency graph. The only declared
# dependency install script belongs to optional macOS-only fsevents.
# Retain platform-specific optional packages required by Vite.
RUN npm ci --include=dev --include=optional --ignore-scripts --no-audit --no-fund

COPY index.html vite.config.ts tsconfig.json security-headers.ts ./
COPY public/ public/
COPY src/ src/
COPY test/ test/

# Packaging only. Mandatory frontend QA is a separate release gate.
ARG VITE_PUBLIC_BASE=/
RUN VITE_PUBLIC_BASE="$VITE_PUBLIC_BASE" npm run build

FROM docker.io/library/node:22.24.0-bookworm-slim@sha256:bb1bfa8eeb0ecbb463fc52f1b689d147b73f53cc57ab6cf0d22eb27504e27070 AS runtime

WORKDIR /app

ENV NODE_ENV=production \
    FRONTEND_HOST=0.0.0.0 \
    FRONTEND_PORT=3000

COPY --from=build /build/dist/ ./dist/
COPY server/start.mjs server/app.mjs server/assets.mjs server/policy.mjs ./server/

# The API target must be explicitly configured at runtime.
# Keep application files root-owned and execute without privileges.
# Compose adds read-only rootfs and resource restrictions in 1.4.
USER 10001:10001

EXPOSE 3000

# Verify the local HTML server without requiring extra packages
# or treating upstream backend availability as frontend liveness.
HEALTHCHECK --start-period=30s --interval=15s --timeout=4s --retries=3 \
    CMD ["node", "-e", "const r=require('node:http').get({host:'127.0.0.1',port:process.env.CLEARSHELF_PUBLIC_ORIGIN?3001:Number(process.env.FRONTEND_PORT),path:process.env.CLEARSHELF_PUBLIC_ORIGIN?'/health':'/login',timeout:2500},s=>{s.resume();s.on('end',()=>process.exit(s.statusCode===200?0:1));s.on('error',()=>process.exit(1))});r.on('timeout',()=>r.destroy());r.on('error',()=>process.exit(1));setTimeout(()=>process.exit(1),3000).unref()"]

ENTRYPOINT ["node", "/app/server/start.mjs"]
CMD []
