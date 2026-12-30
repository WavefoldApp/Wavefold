package app.wavefold.player.data.listentogether;
import java.security.GeneralSecurityException;
/** The retired protocol cannot generate keys or load native libraries. */
final class NativeRoomCrypto {
    static final int RECIPIENT=1, HOST=2;
    private NativeRoomCrypto() {}
    private static GeneralSecurityException retired(){return new GeneralSecurityException("Listen Together retired");}
    static long generate(int kind) throws GeneralSecurityException {throw retired();}
    static void release(long id) {}
    static byte[] publicKey(long id) throws GeneralSecurityException {throw retired();}
    static void validate(int kind,byte[] key) throws GeneralSecurityException {throw retired();}
    static byte[] seal(byte[] key,byte[] msg,byte[] binding) throws GeneralSecurityException {throw retired();}
    static byte[] open(long id,byte[] frame,byte[] binding) throws GeneralSecurityException {throw retired();}
    static byte[] sign(long id,byte[] msg) throws GeneralSecurityException {throw retired();}
    static void verify(byte[] key,byte[] signature,byte[] msg) throws GeneralSecurityException {throw retired();}
}
