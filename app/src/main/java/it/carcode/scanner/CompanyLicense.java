package it.carcode.scanner;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.json.JSONObject;

final class CompanyLicense {
    private static final String LEGACY_ENDPOINT="https://script.google.com/macros/s/AKfycbzZnQ5HCHPpQOixIWDPla5NHVFiRgRsg-NFN280bYVuwKuW8Frz7WppzE__YT36I6g/exec";
    private static final String OFFICIAL_ENDPOINT="https://script.google.com/macros/s/AKfycbzJwFcFfck46z1GF10T0HdsDDzhCiOKjEUGs2tiqxlK_3ySRii62sbQRr1WiAAMlPbn/exec";
    private static final String OFFICIAL_REALM="official";
    private static final String LEGACY_REALM="legacy";
    private static final String ALIAS="carcode.scanner.company.v1";
    private final SharedPreferences prefs;
    private final File cacheRoot;
    private volatile ArchiveAccess access=null;
    private static final class ArchiveAccess {
        final String scope;
        final boolean approved;
        ArchiveAccess(String scope,boolean approved){this.scope=scope;this.approved=approved;}
    }
    final String device;
    CompanyLicense(Context ctx){
        prefs=ctx.getSharedPreferences("company_license_v1",Context.MODE_PRIVATE);
        cacheRoot=new File(ctx.getFilesDir(),"scanner-managed-archive-v1");
        String d=prefs.getString("device",null);
        if(d==null){d=UUID.randomUUID().toString().replace("-","").toUpperCase(java.util.Locale.ROOT);if(!prefs.edit().putString("device",d).commit())throw new IllegalStateException("ID non salvato");}
        device=d;
    }
    private SecretKey key(boolean create)throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
        if(!create)throw new IllegalStateException("Chiave locale mancante");
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());return gen.generateKey();
    }
    boolean associated(){return prefs.contains("binding");}
    void save(JSONObject r)throws Exception{
        if(!device.equals(r.optString("dispositivo"))||r.optString("id").isEmpty()||r.optString("token").length()!=72)throw new IllegalArgumentException("Risposta non valida");
        JSONObject data=new JSONObject().put("id",r.getString("id")).put("token",r.getString("token")).put("realm",OFFICIAL_REALM);
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key(true));c.updateAAD(device.getBytes(StandardCharsets.UTF_8));
        String value=Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(c.doFinal(data.toString().getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
        if(!prefs.edit().putString("binding",value).commit())throw new IllegalStateException("Associazione non salvata");
    }
    JSONObject load()throws Exception{
        String[] parts=prefs.getString("binding","").split(":",-1);if(parts.length!=2)throw new IllegalStateException("Associazione assente");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));c.updateAAD(device.getBytes(StandardCharsets.UTF_8));
        return new JSONObject(new String(c.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8));
    }
    void clear(){if(prefs.edit().remove("binding").commit())access=null;}
    String archiveMode(){
        ArchiveAccess current=access;
        return current==null?"":current.approved?"automatic":"pending";
    }
    String archiveDevice(){return access!=null&&device.matches("[A-F0-9]{32}")?device:"";}
    String currentArchiveScope(){ArchiveAccess current=access;return current==null?null:current.scope;}
    private String archiveScope(JSONObject binding)throws Exception{
        byte[] source=("CarCode.Scanner.Archive.v1\0"+device+"\0"+binding.getString("id")+"\0"+binding.getString("token"))
                .getBytes(StandardCharsets.UTF_8);
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(source);
        return Base64.encodeToString(hash,Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING);
    }
    private ArchiveAccess checkedAccess(String webScope)throws Exception{
        ArchiveAccess current=access;
        if(current==null||!current.approved||!current.scope.equals(webScope))throw new SecurityException("Archivio automatico non abilitato");
        return current;
    }
    private boolean stillAllowed(ArchiveAccess previous){
        ArchiveAccess current=access;
        return current!=null&&current.approved&&previous.scope.equals(current.scope);
    }
    JSONObject archiveCall(String raw,String webScope)throws Exception{
        ArchiveAccess current=checkedAccess(webScope);
        JSONObject binding=load();
        if(!OFFICIAL_REALM.equals(binding.optString("realm"))||!current.scope.equals(archiveScope(binding))
                ||!stillAllowed(current))throw new SecurityException("Archivio automatico non abilitato");
        JSONObject request=new JSONObject().put("azione","scanner_archivio").put("id",binding.getString("id"))
                .put("dispositivo",device).put("token",binding.getString("token"))
                .put("richiesta",ArchiveProtocol.pickingRequest(raw));
        JSONObject answer=post(OFFICIAL_ENDPOINT,request,ArchiveProtocol.MAX_BYTES);
        if(!stillAllowed(current))throw new SecurityException("Collegamento archivio cambiato");
        return ArchiveProtocol.safeReply(answer);
    }
    synchronized String readArchiveCache(String webScope){
        try{
            ArchiveAccess current=checkedAccess(webScope);
            File target=new File(cacheRoot,current.scope+".json");
            try(java.io.InputStream in=new AtomicFile(target).openRead();
                java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream()){
                byte[] buf=new byte[4096];int n;
                while((n=in.read(buf))!=-1){
                    data.write(buf,0,n);
                    if(data.size()>ArchiveProtocol.MAX_BYTES)return "";
                }
                return stillAllowed(current)?data.toString("UTF-8"):"";
            }
        }catch(Exception e){return "";}
    }
    synchronized boolean writeArchiveCache(String payload,String webScope){
        if(payload==null||payload.length()>ArchiveProtocol.MAX_BYTES)return false;
        try{
            ArchiveAccess current=checkedAccess(webScope);
            byte[] data=payload.getBytes(StandardCharsets.UTF_8);
            if(data.length>ArchiveProtocol.MAX_BYTES||!stillAllowed(current)||(!cacheRoot.isDirectory()&&!cacheRoot.mkdirs()))return false;
            AtomicFile cache=new AtomicFile(new File(cacheRoot,current.scope+".json"));
            FileOutputStream out=cache.startWrite();
            try{
                out.write(data);
                if(!stillAllowed(current)){cache.failWrite(out);return false;}
                cache.finishWrite(out);
            }catch(Exception e){cache.failWrite(out);return false;}
            return true;
        }catch(Exception e){return false;}
    }
    JSONObject call(String action,String version,String otp)throws Exception{
        boolean check="scanner_verifica".equals(action);
        if(!check&&!"scanner_associa".equals(action))throw new IllegalArgumentException("Operazione non valida");
        JSONObject d=check?load():new JSONObject();
        String realm=check?d.optString("realm",LEGACY_REALM):OFFICIAL_REALM;
        if(!OFFICIAL_REALM.equals(realm)&&!LEGACY_REALM.equals(realm))throw new SecurityException("Servizio licenza sconosciuto");
        String scope=check&&OFFICIAL_REALM.equals(realm)?archiveScope(d):null;
        d.remove("realm");
        d.put("azione",action).put("dispositivo",device).put("versione",version);if(otp!=null)d.put("otp",otp);
        JSONObject answer=post(OFFICIAL_REALM.equals(realm)?OFFICIAL_ENDPOINT:LEGACY_ENDPOINT,d,65536);
        if(check){
            boolean active=Boolean.TRUE.equals(answer.opt("ok"))&&Boolean.TRUE.equals(answer.opt("attiva"))
                    &&answer.optLong("validForMs",0)>0;
            access=scope!=null&&active?new ArchiveAccess(scope,Boolean.TRUE.equals(answer.opt("archivio_automatico"))):null;
        }
        return answer;
    }
    private static JSONObject post(String endpoint,JSONObject d,int maxBytes)throws Exception{
        URL url=new URL(endpoint);
        for(int i=0;i<4;i++){
            HttpURLConnection c=(HttpURLConnection)url.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(20000);c.setRequestProperty("Accept","application/json");
            try{
                if(i==0){c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");try(java.io.OutputStream out=c.getOutputStream()){out.write(d.toString().getBytes(StandardCharsets.UTF_8));}}
                int status=c.getResponseCode();if(status==301||status==302||status==303){URL next=new URL(url,c.getHeaderField("Location"));if(!"https".equals(next.getProtocol())||!"script.googleusercontent.com".equals(next.getHost())||(next.getPort()!=-1&&next.getPort()!=443))throw new SecurityException("Reindirizzamento non autorizzato");url=next;continue;}
                if(status!=200)throw new java.io.IOException("HTTP "+status);
                try(java.io.InputStream in=c.getInputStream();java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>maxBytes)throw new java.io.IOException("Risposta troppo grande");}return new JSONObject(out.toString("UTF-8"));}
            }finally{c.disconnect();}
        }
        throw new java.io.IOException("Reindirizzamento non riuscito");
    }
}
