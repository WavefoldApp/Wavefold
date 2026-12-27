// Use the same pinned Android apksig library as apksigner, without parsing its human-readable output.
import com.android.apksig.ApkVerifier;
import com.android.apksig.SigningCertificateLineage;
import java.io.File;
import java.security.MessageDigest;
import java.security.cert.X509Certificate;
import java.util.HexFormat;
import java.util.List;

class VerifyReleaseCertificate {
    private static void requireCertificate(X509Certificate certificate, String expected) throws Exception {
        if (certificate == null || !MessageDigest.isEqual(
                HexFormat.of().parseHex(expected),
                MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded()))) {
            throw new SecurityException("Signing certificate mismatch");
        }
    }

    private static void requireLineage(SigningCertificateLineage lineage, String expected) throws Exception {
        if (lineage == null) return;
        if (lineage.size() != 1) throw new SecurityException("Unexpected signing certificate rotation");
        requireCertificate(lineage.getCertificatesInLineage().get(0), expected);
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !args[0].matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Expected pinned SHA-256 and APK path");
        }
        String expected = args[0];
        var result = new ApkVerifier.Builder(new File(args[1])).build().verify();
        if (!result.isVerified() || result.containsErrors()) {
            throw new SecurityException("APK signature verification failed: " + result.getAllErrors());
        }
        List<X509Certificate> signers = result.getSignerCertificates();
        if (signers.size() != 1 || result.getV1SchemeSigners().size() > 1
                || !result.getV1SchemeIgnoredSigners().isEmpty()
                || result.getV2SchemeSigners().size() > 1
                || result.getV3SchemeSigners().size() > 1
                || result.getV31SchemeSigners().size() > 1
                || result.getV32SchemeSigner() != null
                || result.getV4SchemeSigners().size() > 1
                || result.getSourceStampInfo() != null) {
            throw new SecurityException("Unexpected signing certificate configuration");
        }
        requireCertificate(signers.get(0), expected);
        requireLineage(result.getSigningCertificateLineage(), expected);
        for (var signer : result.getV1SchemeSigners()) requireCertificate(signer.getCertificate(), expected);
        for (var signer : result.getV2SchemeSigners()) requireCertificate(signer.getCertificate(), expected);
        for (var signer : result.getV3SchemeSigners()) {
            requireCertificate(signer.getCertificate(), expected);
            requireLineage(signer.getSigningCertificateLineage(), expected);
        }
        for (var signer : result.getV31SchemeSigners()) {
            requireCertificate(signer.getCertificate(), expected);
            requireLineage(signer.getSigningCertificateLineage(), expected);
        }
        for (var signer : result.getV4SchemeSigners()) requireCertificate(signer.getCertificate(), expected);
        System.out.println("APK signature verified against pinned certificate.");
    }
}
