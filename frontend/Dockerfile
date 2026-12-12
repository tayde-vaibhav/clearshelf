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

# Debian Bookworm security tracker fixes the reported OS findings at these
# exact versions. Keep epochs and update only the affected native packages.
RUN apt-get -o APT::Update::Error-Mode=any update \
    && apt-get install -y --no-install-recommends --only-upgrade \
        bsdutils=1:2.38.1-5+deb12u4 \
        libblkid1=2.38.1-5+deb12u4 \
        libc-bin=2.36-9+deb12u15 \
        libc6=2.36-9+deb12u15 \
        libmount1=2.38.1-5+deb12u4 \
        libpam-modules=1.5.2-6+deb12u3 \
        libpam-modules-bin=1.5.2-6+deb12u3 \
        libpam-runtime=1.5.2-6+deb12u3 \
        libpam0g=1.5.2-6+deb12u3 \
        libsmartcols1=2.38.1-5+deb12u4 \
        libuuid1=2.38.1-5+deb12u4 \
        libzstd1=1.5.4+dfsg2-5+deb12u1 \
        mount=2.38.1-5+deb12u4 \
        util-linux=2.38.1-5+deb12u4 \
        util-linux-extra=2.38.1-5+deb12u4 \
        zlib1g=1:1.2.13.dfsg-1+deb12u1 \
    && dpkg-query -W -f='${Package}=${Version}\n' \
        bsdutils libblkid1 libc-bin libc6 libmount1 libpam-modules \
        libpam-modules-bin libpam-runtime libpam0g libsmartcols1 libuuid1 \
        libzstd1 mount util-linux util-linux-extra zlib1g

ENV NODE_ENV=production \
    FRONTEND_HOST=0.0.0.0 \
    FRONTEND_PORT=3000

# The runtime entrypoint and healthcheck require Node.js only. npm, npx and
# npm's bundled dependency tree are build tooling and are not part of the
# frontend runtime contract; exclude them from the final image so scanner
# findings for bundled npm packages cannot persist in the runtime filesystem.
RUN rm -rf /usr/local/lib/node_modules/npm \
    && rm -f /usr/local/bin/npm /usr/local/bin/npx \
    && test ! -e /usr/local/lib/node_modules/npm \
    && test ! -e /usr/local/bin/npm \
    && test ! -e /usr/local/bin/npx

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
