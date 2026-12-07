package com.kladero.veratag.opencms.http;

public interface BackendTransport {
    BackendResponse execute(BackendRequest request);
}
