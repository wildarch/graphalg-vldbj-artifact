FROM debian:trixie-slim

ADD https://github.com/flowlog-rs/flowlog/releases/download/flowlog-compiler-v0.8.0/flowlog-compiler-0.8.0-x86_64-unknown-linux-gnu.tar.gz /flowlog.tar.gz
RUN tar xvf /flowlog.tar.gz \
    && mv /flowlog-compiler-0.8.0-x86_64-unknown-linux-gnu/flowlog-compiler /usr/local/bin/ \
    && rm -r /flowlog.tar.gz /flowlog-compiler-0.8.0-x86_64-unknown-linux-gnu