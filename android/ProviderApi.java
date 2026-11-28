package se.calz.trepart;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;
import org.json.*;

final class ProviderApi {
    interface Connections {HttpURLConnection open(URL url)throws IOException;}
    final Connections connections;
    volatile HttpURLConnection active;
    ProviderApi(){this(url->(HttpURLConnection)url.openConnection());}
    ProviderApi(Connections connections){this.connections=connections;}
    void stop(){HttpURLConnection c=active;if(c!=null)new Thread(c::disconnect,"trepart-stop").start();}
    static final int MAX_RESPONSE_BYTES=16*1024*1024;
    JSONObject request(ChatProvider provider,String path,JSONObject body,String key,BooleanSupplier cancelled)throws Exception{
        if(cancelled.getAsBoolean())throw new IOException("Avbrutet");
        if(body!=null&&key.isEmpty())throw new IOException("Lägg till API-nyckel för "+provider.name+".");
        HttpURLConnection c=connections.open(new URL(provider.baseUrl+path));active=c;
        try{
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(180000);
            if(!key.isEmpty())c.setRequestProperty("Authorization","Bearer "+key);
            c.setRequestProperty("Content-Type","application/json");
            if(provider==ChatProvider.OPENROUTER)c.setRequestProperty("X-OpenRouter-Title","Trepart API");
            if(cancelled.getAsBoolean())throw new IOException("Avbrutet");
            if(body!=null){c.setRequestMethod("POST");c.setDoOutput(true);try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}}
            if(cancelled.getAsBoolean())throw new IOException("Avbrutet");
            int code=c.getResponseCode();InputStream stream=code>=200&&code<300?c.getInputStream():c.getErrorStream();String raw="";
            if(stream!=null)try(InputStream in=stream){raw=readUtf8(in);}
            JSONObject response;try{response=new JSONObject(raw);}catch(Exception e){throw new IOException(provider.name+" svarade med HTTP "+code+". Försök igen senare.");}
            if(code<200||code>=300||(response.has("error")&&!response.isNull("error"))){
                String hint=code==401?"Ogiltig API-nyckel. ":code==402?"Otillräckligt saldo. ":code==429?"Tillfällig anropsgräns. Vänta och försök igen. ":"";
                throw new IOException(provider.name+": "+hint+"HTTP "+code+": "+ChatProvider.error(response));}
            return response;
        }finally{c.disconnect();if(active==c)active=null;}
    }
    private static String readUtf8(InputStream in)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
        while((n=in.read(buf))!=-1){if(out.size()+n>MAX_RESPONSE_BYTES)throw new IOException("Svaret var för stort.");out.write(buf,0,n);}
        return new String(out.toByteArray(),StandardCharsets.UTF_8);
    }
}
