FROM docker.io/library/eclipse-temurin:25-jdk-noble@sha256:e1a6ad3d4280bd8c0e501c240b51c85534caf2322a2ae9156fc64ed263f3892f
WORKDIR /verify
RUN apt-get -o APT::Update::Error-Mode=any update \
    && apt-get install -y --no-install-recommends --no-upgrade unzip=6.0-28ubuntu4.1 \
    && rm -rf /var/lib/apt/lists/*
COPY . .
