package se.calz.trepart;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.StandardOpenOption;
import java.util.function.BooleanSupplier;
import org.json.*;

/** Preserve unreadable history before allowing a fresh, persistable session store. */
final class HistoryRecovery {
    static JSONObject parse(String raw)throws JSONException {
        JSONObject store=new JSONObject(raw);
        java.util.Iterator<String> ids=store.keys();
        while(ids.hasNext()){
            String id=ids.next();
            JSONObject session=store.getJSONObject(id);
            JSONArray people=session.getJSONArray("people"), messages=session.getJSONArray("messages");
            for(int i=0;i<people.length();i++){
                JSONObject person=people.getJSONObject(i);
                validateProvider(person.optString("provider","openrouter"));
            }
            for(int i=0;i<messages.length();i++){
                JSONObject msg=messages.getJSONObject(i);
                if(msg.has("provider")&&!msg.isNull("provider"))validateProvider(msg.optString("provider","openrouter"));
                if(msg.has("attachments")&&!msg.isNull("attachments")){
                    JSONArray files=msg.getJSONArray("attachments");
                    for(int j=0;j<files.length();j++){
                        JSONObject file=files.getJSONObject(j);
                        file.getString("name");file.getString("content");
                    }
                }
            }
        }
        return store;
    }

    private static void validateProvider(String id)throws JSONException {
        try{ChatProvider.get(id);}catch(IllegalArgumentException e){throw new JSONException(e.getMessage());}
    }

    static File recover(File directory,String backup,BooleanSupplier reset)throws IOException {
        if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Kunde inte skapa säkerhetskopians mapp.");
        File file=File.createTempFile("history-", ".json", directory);
        // Never reset before the complete UTF-8 backup has reached the filesystem.
        try(FileOutputStream out=new FileOutputStream(file)){
            out.write(backup.getBytes(StandardCharsets.UTF_8));out.getFD().sync();
        }
        try(FileChannel dir=FileChannel.open(directory.toPath(),StandardOpenOption.READ)){dir.force(true);}catch(IOException ignored){}
        if(!reset.getAsBoolean())throw new IOException("Säkerhetskopian finns kvar, men ny historik kunde inte sparas. Försök igen.");
        return file;
    }
}
