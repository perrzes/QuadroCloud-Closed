package de.perrzes.quadrocloud.controller.security;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Arrays;
import java.util.Base64;

final class BedrockIdentity {
    private static final int FIELD_BYTES = 48;
    private static final byte[] SECP384R1 = {0x06, 0x05, 0x2B, (byte) 0x81, 0x04, 0x00, 0x22};

    private BedrockIdentity() {}

    static String generate() throws IOException {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp384r1"));
            return pem(generator.generateKeyPair());
        } catch (GeneralSecurityException e) {
            throw new IOException("Cannot create the Bedrock identity", e);
        }
    }

    private static String pem(KeyPair pair) throws IOException {
        ECPublicKey publicKey = (ECPublicKey) pair.getPublic();
        ByteArrayOutputStream point = new ByteArrayOutputStream();
        point.write(0);
        point.write(4);
        point.write(fixed(publicKey.getW().getAffineX()));
        point.write(fixed(publicKey.getW().getAffineY()));

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(new byte[] {0x02, 0x01, 0x01});
        body.write(tagged(0x04, fixed(((ECPrivateKey) pair.getPrivate()).getS())));
        body.write(tagged(0xA0, SECP384R1));
        body.write(tagged(0xA1, tagged(0x03, point.toByteArray())));

        String encoded =
                Base64.getMimeEncoder(64, new byte[] {'\n'})
                        .encodeToString(tagged(0x30, body.toByteArray()));
        return "-----BEGIN EC PRIVATE KEY-----\n" + encoded + "\n-----END EC PRIVATE KEY-----\n";
    }

    private static byte[] tagged(int tag, byte[] content) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        if (content.length > 127) {
            out.write(0x81);
        }
        out.write(content.length);
        out.write(content);
        return out.toByteArray();
    }

    private static byte[] fixed(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length == FIELD_BYTES) {
            return bytes;
        }
        if (bytes.length > FIELD_BYTES) {
            return Arrays.copyOfRange(bytes, bytes.length - FIELD_BYTES, bytes.length);
        }
        byte[] padded = new byte[FIELD_BYTES];
        System.arraycopy(bytes, 0, padded, FIELD_BYTES - bytes.length, bytes.length);
        return padded;
    }
}
