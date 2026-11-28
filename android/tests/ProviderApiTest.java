package se.calz.trepart;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class ProviderApiTest {
    static int checks;
    static void check(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    static class FakeConnection extends HttpURLConnection {
        int code;String response;ByteArrayOutputStream sent=new ByteArrayOutputStream();boolean disconnected;
        FakeConnection(URL url,int code,String response){super(url);this.code=code;this.response=response;}
        public void connect(){}public void disconnect(){disconnected=true;}public boolean usingProxy(){return false;}
        public int getResponseCode(){return code;}
        public OutputStream getOutputStream(){return sent;}
        public InputStream getInputStream(){return new ByteArrayInputStream(response.getBytes(StandardCharsets.UTF_8));}
        public InputStream getErrorStream(){return getInputStream();}
    }
    public static void main(String[] args)throws Exception{
        JSONObject raw=new JSONObject(Files.readString(Path.of("tests/fixtures/venice-models.json")));
        JSONArray venice=ChatProvider.VENICE.catalog(raw);
        check(venice.length()==2,"Public catalog fixture is parsed");
        for(int i=0;i<venice.length();i++){
            JSONObject m=venice.getJSONObject(i),source=null;
            for(int j=0;j<raw.getJSONArray("data").length();j++){JSONObject s=raw.getJSONArray("data").getJSONObject(j);if(s.getString("id").equals(m.getString("id")))source=s;}
            JSONObject spec=source.getJSONObject("model_spec");
            check(m.getString("name").equals(spec.getString("name")),"Venice nested name");
            check(m.getJSONObject("pricing").getDouble("prompt")==spec.getJSONObject("pricing").getJSONObject("input").getDouble("usd")/1000000,"Venice pricing converts per-million units exactly once");
            check(m.getString("privacy").equals(spec.getString("privacy")),"Privacy label preserved");
            check(m.getString("provider").equals("venice"),"Provider identity retained");
        }
        JSONObject offline=new JSONObject(raw.getJSONArray("data").getJSONObject(0).toString());offline.getJSONObject("model_spec").put("offline",true);
        check(ChatProvider.VENICE.normalize(offline)==null,"Offline models excluded");offline.put("type","image");check(ChatProvider.VENICE.normalize(offline)==null,"Non-chat models excluded");
        JSONObject or=new JSONObject("{\"id\":\"vendor/model\",\"name\":\"Existing model\",\"pricing\":{\"prompt\":\"0.000002\",\"completion\":\"0.000004\"}}");
        check(ChatProvider.OPENROUTER.normalize(or).getJSONObject("pricing").getDouble("prompt")==.000002,"OpenRouter prices unchanged");
        JSONObject orImgOnly=new JSONObject("{\"id\":\"vendor/image-only\",\"name\":\"Image only\",\"architecture\":{\"output_modalities\":[\"image\"]}}");
        check(ChatProvider.OPENROUTER.normalize(orImgOnly)==null,"OpenRouter non-text output models excluded");
        JSONObject orText=new JSONObject("{\"id\":\"vendor/text-model\",\"name\":\"Text model\",\"architecture\":{\"output_modalities\":[\"text\"]}}");
        check(ChatProvider.OPENROUTER.normalize(orText)!=null,"OpenRouter text output models retained");
        check(ChatProvider.get("")==ChatProvider.OPENROUTER,"Legacy participant without provider remains OpenRouter");
        boolean unknown=false;try{ChatProvider.get("unknown");}catch(IllegalArgumentException expected){unknown=true;}check(unknown,"Unknown provider must never silently route to another host");
        ArrayList<FakeConnection> calls=new ArrayList<>();Queue<String> responses=new ArrayDeque<>();Queue<Integer> statuses=new ArrayDeque<>();
        ProviderApi api=new ProviderApi(url->{FakeConnection c=new FakeConnection(url,statuses.remove(),responses.remove());calls.add(c);return c;});
        responses.add(raw.toString());statuses.add(200);api.request(ChatProvider.VENICE,ChatProvider.VENICE.modelsPath,null,"",()->false);
        check(calls.get(0).getURL().toString().equals("https://api.venice.ai/api/v1/models?type=text"),"Public catalog uses Venice host and text filter");
        check(calls.get(0).getRequestProperty("Authorization")==null,"No fake authorization on public catalog");
        JSONArray messages=new JSONArray().put(new JSONObject().put("role","user").put("content","Hej"));
        ChatProvider[] providers={ChatProvider.OPENROUTER,ChatProvider.VENICE};String[] keys={"test-router-only","test-venice-only"};
        for(int i=0;i<providers.length;i++){
            ChatProvider p=providers[i];responses.add("{\"choices\":[{\"message\":{\"content\":\"Svar "+i+"\"},\"finish_reason\":\"stop\"}],\"usage\":{\"prompt_tokens\":10,\"completion_tokens\":4}}");statuses.add(200);
            JSONObject response=api.request(p,"/chat/completions",p.completion("test-model",messages,600),keys[i],()->false);
            FakeConnection c=calls.get(calls.size()-1);JSONObject body=new JSONObject(c.sent.toString("UTF-8"));
            check(c.getURL().toString().equals(p.baseUrl+"/chat/completions"),"Completion routed to correct host");
            check(c.getRequestProperty("Authorization").equals("Bearer "+keys[i]),"Correct provider-specific credential");
            check(c.getRequestMethod().equals("POST")&&!c.getInstanceFollowRedirects(),"POST and redirects disabled");
            check(body.getInt("max_tokens")==600&&!body.getBoolean("stream"),"Budget retained");
            if(p==ChatProvider.VENICE){check(!body.getJSONObject("venice_parameters").getBoolean("include_venice_system_prompt"),"Use participant's own role");check(body.getJSONArray("messages").length()==2,"Venice sees previous provider answer");}
            else check(!body.has("venice_parameters"),"No Venice settings sent to OpenRouter");
            messages.put(response.getJSONArray("choices").getJSONObject(0).getJSONObject("message"));
            check(c.disconnected,"Connection always closed");
        }
        responses.add("{\"error\":\"Invalid Venice key\"}");statuses.add(401);
        boolean failed=false;try{api.request(ChatProvider.VENICE,"/chat/completions",ChatProvider.VENICE.completion("x",messages,600),"bad-test-key",()->false);}catch(IOException e){failed=e.getMessage().contains("Invalid Venice key");}check(failed,"Venice string errors preserved");
        int before=calls.size();try{api.request(ChatProvider.VENICE,"/chat/completions",new JSONObject(),"",()->false);}catch(IOException expected){}check(before==calls.size(),"No paid request without key");
        try{api.request(ChatProvider.OPENROUTER,"/models/user",null,"test",()->true);}catch(IOException expected){}check(before==calls.size(),"Cancellation prevents next provider call");
        responses.add("{\"error\":null,\"choices\":[{\"message\":{\"content\":\"OK\"}}]}");statuses.add(200);
        JSONObject nullErr=api.request(ChatProvider.OPENROUTER,"/chat/completions",ChatProvider.OPENROUTER.completion("x",messages,600),"test-key",()->false);
        check(nullErr.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content").equals("OK"),"JSON null error field does not reject valid response");
        JSONObject e2ee=new JSONObject().put("provider","venice").put("privacy","private").put("supports_e2ee",true);
        check(ChatProvider.privacy(e2ee).contains("E2EE aktiveras inte"),"Never imply E2EE is active");
        System.out.println(checks+" provider/API checks passed (simulated HTTP, public catalog fixture).");
    }
}
