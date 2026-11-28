package se.calz.trepart;

import org.json.*;
import java.util.*;

/** Provider-specific endpoints and catalog formats; credentials never live in catalog entries. */
final class ChatProvider {
    static final ChatProvider OPENROUTER=new ChatProvider("openrouter","OpenRouter","https://openrouter.ai/api/v1","/models/user");
    static final ChatProvider VENICE=new ChatProvider("venice","Venice","https://api.venice.ai/api/v1","/models?type=text");
    static final ChatProvider[] ALL={OPENROUTER,VENICE};
    final String id,name,baseUrl,modelsPath;
    private ChatProvider(String id,String name,String base,String path){this.id=id;this.name=name;this.baseUrl=base;this.modelsPath=path;}
    static ChatProvider get(String id){if(id==null||id.isEmpty()||id.equals("openrouter"))return OPENROUTER;if(id.equals("venice"))return VENICE;throw new IllegalArgumentException("Okänd leverantör: "+id);}
    boolean publicCatalog(){return this==VENICE;}
    JSONObject normalize(JSONObject raw)throws JSONException{
        if(raw.optString("id").isEmpty())return null;
        JSONObject m=new JSONObject();m.put("id",raw.getString("id"));m.put("provider",id);
        if(this==VENICE){
            if(!raw.optString("type","text").equals("text"))return null;
            JSONObject spec=raw.optJSONObject("model_spec");if(spec==null)return null;
            if(spec.optBoolean("offline"))return null;
            m.put("name",spec.optString("name",raw.getString("id")));
            m.put("context_length",spec.optInt("availableContextTokens",raw.optInt("context_length")));
            m.put("privacy",spec.optString("privacy","unknown"));
            JSONObject caps=spec.optJSONObject("capabilities");
            m.put("supports_e2ee",caps!=null&&caps.optBoolean("supportsE2EE"));
            m.put("supports_tee",caps!=null&&caps.optBoolean("supportsTeeAttestation"));
            JSONObject pricing=spec.optJSONObject("pricing");
            if(pricing!=null){JSONObject in=pricing.optJSONObject("input"),out=pricing.optJSONObject("output");
                if(in!=null&&out!=null&&in.has("usd")&&out.has("usd"))m.put("pricing",new JSONObject().put("prompt",in.getDouble("usd")/1000000).put("completion",out.getDouble("usd")/1000000));}
            m.put("endpoints",new JSONArray().put("/api/v1/chat/completions"));
        }else{
            JSONObject arch=raw.optJSONObject("architecture");
            if(arch!=null){JSONArray out=arch.optJSONArray("output_modalities");
                if(out!=null&&out.length()>0){boolean hasText=false;for(int i=0;i<out.length();i++)if("text".equals(out.optString(i)))hasText=true;if(!hasText)return null;}}
            for(String f:new String[]{"name","pricing","context_length","top_provider","endpoints"})if(raw.has(f))m.put(f,raw.get(f));
        }
        return chatModel(m)?m:null;
    }
    static boolean chatModel(JSONObject model){JSONArray a=model.optJSONArray("endpoints");List<String> paths=null;if(a!=null){paths=new ArrayList<>();for(int i=0;i<a.length();i++)paths.add(a.optString(i));}return RouterProtocol.chatModel(model.optString("id"),paths);}
    JSONArray catalog(JSONObject response)throws JSONException{JSONArray data=response.getJSONArray("data");ArrayList<JSONObject> list=new ArrayList<>();for(int i=0;i<data.length();i++){JSONObject m=normalize(data.getJSONObject(i));if(m!=null)list.add(m);}list.sort((a,b)->a.optString("name").compareToIgnoreCase(b.optString("name")));return new JSONArray(list);}
    JSONObject completion(String model,JSONArray messages,int limit)throws JSONException{
        JSONObject body=new JSONObject().put("model",model).put("messages",messages).put("max_tokens",limit).put("stream",false);
        if(this==VENICE)body.put("venice_parameters",new JSONObject().put("include_venice_system_prompt",false));
        return body;
    }
    static String privacy(JSONObject m){
        if(!m.optString("provider").equals("venice"))return "";
        String value=m.optString("privacy");
        String label=value.equals("private")?"Private · enligt Venice":value.equals("anonymized")?"Anonymiserad · innehåll skickas vidare":"Integritetsnivå ej angiven";
        return label+(m.optBoolean("supports_e2ee")?" · E2EE aktiveras inte i Trepart":"");
    }
    static String error(JSONObject response){Object e=response.opt("error");if(e instanceof JSONObject)return ((JSONObject)e).optString("message","Anropet misslyckades.");if(e instanceof String)return (String)e;return "Anropet misslyckades.";}
}
