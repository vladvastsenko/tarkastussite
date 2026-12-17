import java.io.OutputStream;
import java.nio.file.Path;
import java.security.CodeSigner;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.jar.JarFile;
import java.util.zip.ZipFile;

class VerifySiteBundleSignature {
    public static void main(String[] args) throws Exception {
        int count = 0;
        var digest = MessageDigest.getInstance("SHA-256");
        try (var jar = new JarFile(Path.of(args[0]).toFile(), true, ZipFile.OPEN_READ)) {
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                var name = entry.getName().toUpperCase(Locale.ROOT);
                if (entry.isDirectory() || name.equals("META-INF/MANIFEST.MF")
                        || name.matches("META-INF/[^/]+\\.(SF|RSA|DSA|EC)")) continue;
                try (var input = jar.getInputStream(entry)) {
                    input.transferTo(OutputStream.nullOutputStream());
                }
                CodeSigner[] signers = entry.getCodeSigners();
                if (signers == null || signers.length != 1) {
                    throw new SecurityException("Exactly one upload signer required for " + entry.getName());
                }
                byte[] cert = signers[0].getSignerCertPath().getCertificates().get(0).getEncoded();
                if (!HexFormat.of().formatHex(digest.digest(cert)).equalsIgnoreCase(args[1])) {
                    throw new SecurityException("Unexpected upload certificate for " + entry.getName());
                }
                count++;
            }
        }
        if (count < 1) throw new SecurityException("No signed payload entries");
        System.out.println("Verified upload certificate on " + count + " AAB payload entries.");
    }
}
