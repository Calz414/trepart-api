package se.calz.trepart;

import java.io.*;
import java.nio.charset.StandardCharsets;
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
            session.getJSONArray("people");session.getJSONArray("messages");
        }
        return store;
    }

    static File recover(File directory,String backup,BooleanSupplier reset)throws IOException {
        if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Kunde inte skapa säkerhetskopians mapp.");
        File file=File.createTempFile("history-", ".json", directory);
        // Never reset before the complete UTF-8 backup has reached the filesystem.
        try(FileOutputStream out=new FileOutputStream(file)){
            out.write(backup.getBytes(StandardCharsets.UTF_8));out.getFD().sync();
        }
        if(!reset.getAsBoolean())throw new IOException("Säkerhetskopian finns kvar, men ny historik kunde inte sparas. Försök igen.");
        return file;
    }
}
