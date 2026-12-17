FROM umbradb/umbra:26.11

USER root
ARG SERVER_UID=1000
ARG SERVER_GID=1000

RUN groupadd -r umbra-graphalytics --gid=${SERVER_UID} \
    && useradd -r -g umbra-graphalytics --uid=${SERVER_GID} umbra-graphalytics \
    && chown -R umbra-graphalytics:umbra-graphalytics ${UMBRA_DB}

USER umbra-graphalytics