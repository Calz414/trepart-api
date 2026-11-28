package se.calz.trepart;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

public class HistoryRecoveryTest {
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("trepart-history-test");
        try{
            for(String bad:new String[]{"broken åäö", "[]", "{\"id\":{}}"}){
                try{HistoryRecovery.parse(bad);throw new AssertionError("Invalid history accepted");}catch(org.json.JSONException expected){}
            }
            HistoryRecovery.parse("{}");HistoryRecovery.parse("{\"id\":{\"people\":[],\"messages\":[]}}");
            String backup="Original broken data åäö 日本語";AtomicBoolean reset=new AtomicBoolean(false);
            File saved=HistoryRecovery.recover(dir.toFile(),backup,()->{
                try(var files=Files.list(dir)){
                    Path archived=files.findFirst().orElseThrow();
                    if(!Files.readString(archived,StandardCharsets.UTF_8).equals(backup))throw new AssertionError("Reset before complete backup");
                }catch(IOException e){throw new RuntimeException(e);}
                reset.set(true);return true;
            });
            if(!reset.get()||!saved.isFile())throw new AssertionError("Recovery failed");
            reset.set(false);
            try{HistoryRecovery.recover(saved,backup,()->{reset.set(true);return true;});throw new AssertionError("Backup failure accepted");}catch(IOException expected){}
            if(reset.get())throw new AssertionError("Reset ran despite failed backup");
            try{HistoryRecovery.recover(dir.toFile(),backup,()->false);throw new AssertionError("Reset failure accepted");}catch(IOException expected){}
            try(var files=Files.list(dir)){if(files.count()!=2)throw new AssertionError("Backup lost after reset failure");}
            System.out.println("History recovery checks passed: invalid history, UTF-8 archive, backup-before-reset, failure retention.");
        }finally{try(var files=Files.list(dir)){for(Path p:(Iterable<Path>)files::iterator)Files.delete(p);}Files.delete(dir);}
    }
}
