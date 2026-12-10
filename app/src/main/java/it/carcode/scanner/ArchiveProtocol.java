package it.carcode.scanner;

import org.json.JSONObject;

/** Only the scoped picking protocol is available through the managed bridge. */
final class ArchiveProtocol {
    static final int MAX_BYTES=8_000_000;
    private ArchiveProtocol(){}
    static JSONObject pickingRequest(String raw)throws Exception{
        if(raw==null||raw.length()>8192)throw new IllegalArgumentException("Richiesta non valida");
        JSONObject from=new JSONObject(raw);
        String action=from.optString("action","");
        JSONObject out=new JSONObject().put("action",action).put("compact",true);
        switch(action){
            case "pull":break;
            case "claim":case "release":copy(from,out,"id",120);break;
            case "scan":copy(from,out,"id",120);copy(from,out,"code",200);break;
            case "undo":copy(from,out,"id",120);copy(from,out,"sku",200);break;
            case "close":copy(from,out,"id",120);copy(from,out,"operator",100);break;
            case "product_media":
                copy(from,out,"id",120);copy(from,out,"sku",200);
                copy(from,out,"link",1800);copy(from,out,"image",1800);break;
            default:throw new IllegalArgumentException("Operazione non consentita");
        }
        return out;
    }
    private static void copy(JSONObject from,JSONObject out,String key,int max)throws Exception{
        Object item=from.opt(key);
        if(!(item instanceof String))throw new IllegalArgumentException("Campo non valido");
        String value=(String)item;
        if(value.trim().isEmpty()||value.length()>max)throw new IllegalArgumentException("Campo non valido");
        out.put(key,value);
    }
    static JSONObject safeReply(JSONObject in)throws Exception{
        if(!Boolean.TRUE.equals(in.opt("ok"))){
            String reason=in.optString("error",in.optString("errore",""));
            if(reason.length()>180||reason.contains("://")||reason.isEmpty())
                reason="Archivio ordini non disponibile. Riprova da CarCode.";
            return new JSONObject().put("ok",false).put("error",reason);
        }
        JSONObject out=new JSONObject().put("ok",true);
        for(String key:new String[]{"serverTime","catalog","orders","delta","id","order","expired"})
            if(in.has(key))out.put(key,in.get(key));
        if(Boolean.TRUE.equals(out.opt("delta"))){
            if(out.optJSONObject("order")==null||out.optString("id","").isEmpty())
                throw new IllegalArgumentException("Risposta archivio non valida");
        }else if(out.optJSONObject("orders")==null||out.optJSONObject("catalog")==null)
            throw new IllegalArgumentException("Risposta archivio non valida");
        return out;
    }
}
