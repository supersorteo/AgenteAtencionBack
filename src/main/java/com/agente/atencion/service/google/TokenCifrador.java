package com.agente.atencion.service.google;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

@Component
public class TokenCifrador {

    private static final int BYTES_IV = 12;
    private static final SecureRandom RND = new SecureRandom();

    private final String clave;

    public TokenCifrador(@Value("${app.google.token-key:}") String clave) {
        this.clave = clave;
    }

    public boolean configurado() {
        return !clave.isBlank();
    }

    public String cifrar(String texto) {
        byte[] iv = new byte[BYTES_IV];
        RND.nextBytes(iv);
        byte[] cifrado = aplicar(Cipher.ENCRYPT_MODE, iv, texto.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(
            ByteBuffer.allocate(iv.length + cifrado.length).put(iv).put(cifrado).array());
    }

    public String descifrar(String guardado) {
        ByteBuffer datos = ByteBuffer.wrap(Base64.getDecoder().decode(guardado));
        byte[] iv = new byte[BYTES_IV];
        datos.get(iv);
        byte[] cifrado = new byte[datos.remaining()];
        datos.get(cifrado);
        return new String(aplicar(Cipher.DECRYPT_MODE, iv, cifrado), StandardCharsets.UTF_8);
    }

    private byte[] aplicar(int modo, byte[] iv, byte[] datos) {
        if (!configurado()) throw new IllegalStateException("Falta app.google.token-key");
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(clave.getBytes(StandardCharsets.UTF_8));
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(modo, new SecretKeySpec(bytes, "AES"), new GCMParameterSpec(128, iv));
            return cipher.doFinal(datos);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo cifrar o descifrar el permiso de Google", e);
        }
    }
}
