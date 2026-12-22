package pt.ignispyro.drive;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Keystore-backed private envelope for the first-party Drive session only. Run off UI thread. */
final class GoogleSessionVault {
    private static final String PROVIDER="AndroidKeyStore";
    private static final String ALIAS=(BuildConfig.DRIVE_GOOGLE_QA?"pt.ignispyro.drive.account.qa.session.v1":"pt.ignispyro.drive.account.prod.session.v1");
    private static final String CIPHER="AES/GCM/NoPadding";
    private static final int IV_BYTES=12, MAX_STAMP=4096, TAG_BYTES=16;
    private static final byte[] AAD=(BuildConfig.DRIVE_GOOGLE_QA?"pt.ignispyro.drive/account-qa/session-envelope/v1":"pt.ignispyro.drive/account-prod/session-envelope/v1").getBytes(StandardCharsets.UTF_8);
    private final SharedPreferences encrypted;
    GoogleSessionVault(Context context){
        encrypted=context.getApplicationContext().getSharedPreferences(BuildConfig.DRIVE_GOOGLE_QA?"drive.session.qa.private.v1":"drive.session.prod.private.v1",Context.MODE_PRIVATE);
    }
    private KeyStore keyStore()throws Exception{
        KeyStore keys=KeyStore.getInstance(PROVIDER);keys.load(null);return keys;
    }
    private SecretKey key(KeyStore keys,boolean create)throws Exception{
        Key cached=keys.getKey(ALIAS,null);
        if(cached instanceof SecretKey)return (SecretKey)cached;
        if(!create)return null;
        KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,PROVIDER);
        g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).setRandomizedEncryptionRequired(true).build());
        return g.generateKey();
    }
    synchronized void save(byte[] driveSession)throws Exception{
        if(driveSession==null||driveSession.length==0||driveSession.length>MAX_STAMP)throw new IllegalArgumentException("Invalid Drive session envelope");
        Cipher cipher=Cipher.getInstance(CIPHER);
        cipher.init(Cipher.ENCRYPT_MODE,key(keyStore(),true));cipher.updateAAD(AAD);
        byte[] iv=cipher.getIV(),payload=cipher.doFinal(driveSession);
        if(iv.length!=IV_BYTES)throw new IllegalStateException("Unexpected vault IV");
        byte[] envelope=ByteBuffer.allocate(1+iv.length+payload.length).put((byte)1).put(iv).put(payload).array();
        if(!encrypted.edit().putString("sealed",Base64.encodeToString(envelope,Base64.NO_WRAP)).commit())
            throw new IllegalStateException("Drive session could not be stored");
    }
    synchronized byte[] load()throws Exception{
        String encoded=encrypted.getString("sealed",null);
        if(encoded==null)return null;
        if(encoded.length()>5600)throw new IllegalStateException("Invalid Drive session envelope");
        byte[] envelope=Base64.decode(encoded,Base64.NO_WRAP);
        if(envelope.length<=1+IV_BYTES+TAG_BYTES||envelope.length>1+IV_BYTES+TAG_BYTES+MAX_STAMP||envelope[0]!=1)
            throw new IllegalStateException("Invalid Drive session envelope");
        SecretKey key=key(keyStore(),false);
        if(key==null)throw new IllegalStateException("Drive session key unavailable");
        Cipher cipher=Cipher.getInstance(CIPHER);
        cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(TAG_BYTES*8,envelope,1,IV_BYTES));
        cipher.updateAAD(AAD);
        return cipher.doFinal(envelope,1+IV_BYTES,envelope.length-1-IV_BYTES);
    }
    synchronized void clear()throws Exception{
        boolean erased=encrypted.edit().remove("sealed").commit();
        keyStore().deleteEntry(ALIAS);
        if(!erased)throw new IllegalStateException("Unable to clear Drive preferences");
    }
}
