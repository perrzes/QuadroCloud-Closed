package de.perrzes.quadrocloud.shield.edge;

import io.netty.handler.codec.DecoderException;

final class ProtocolViolationException extends DecoderException {
    ProtocolViolationException(String message) {
        super(message);
    }
}
