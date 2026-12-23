import java.nio.file.*;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.*;

/** Encrypts the menu picture for the mod:  java Seal.java <picture> <server address> <output>   See Sealed.java for the format. */
public class Seal {
    public static void main(String[] a) throws Exception {
        byte[] salt = new byte[16], iv = new byte[12];
        SecureRandom random = new SecureRandom();
        random.nextBytes(salt);
        random.nextBytes(iv);
        byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(a[1].toCharArray(), salt, 600_000, 256)).getEncoded();
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        byte[] body = c.doFinal(Files.readAllBytes(Path.of(a[0])));
        byte[] out = new byte[28 + body.length];
        System.arraycopy(salt, 0, out, 0, 16);
        System.arraycopy(iv, 0, out, 16, 12);
        System.arraycopy(body, 0, out, 28, body.length);
        Files.write(Path.of(a[2]), out);
    }
}
