package sborka.core;

import java.security.GeneralSecurityException;
import java.util.Arrays;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** A file only friends can open: 16 bytes of salt, 12 of nonce, then AES-256-GCM. The password is not in the repository. */
public final class Sealed {
    /** Null when the password is wrong. */
    public static byte[] open(byte[] file, String password) throws GeneralSecurityException {
        byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(new PBEKeySpec(password.toCharArray(), Arrays.copyOf(file, 16), 600_000, 256)).getEncoded();
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, file, 16, 12));
        try { return c.doFinal(file, 28, file.length - 28); }
        catch (AEADBadTagException e) { return null; }
    }
}
