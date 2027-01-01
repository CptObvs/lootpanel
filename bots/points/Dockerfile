# The lightweight channel points miner, see README.md.
FROM debian:13 AS build
ARG BLOOD=0.0.30
ARG BLOOD_SHA256=634709a5df3dcea0b6922ad6d48c426cfe92987f1457c4a13e678ab4915cf1ab
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates clang curl git lld
RUN curl -fsSLo /tmp/blood.tar.gz \
        "https://github.com/anomalyco/blood/releases/download/v$BLOOD/blood-$BLOOD-linux-x86_64.tar.gz" \
    && echo "$BLOOD_SHA256  /tmp/blood.tar.gz" | sha256sum -c \
    && mkdir /opt/blood && tar xzf /tmp/blood.tar.gz -C /opt/blood
ENV PATH="/opt/blood:$PATH" BLOOD_CPU=generic
WORKDIR /points
COPY *.blood package.lock ./
RUN blood test && blood build points.main -o /points/points

FROM debian:13-slim
# curl sends what Blood cannot yet, see twitch.blood.
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates curl && rm -rf /var/lib/apt/lists/*
COPY --from=build /points/points /usr/local/bin/points
# Where LootPanel puts the files of all points miners.
WORKDIR /usr/src/app
USER 10001
CMD ["points"]
