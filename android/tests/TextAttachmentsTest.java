package se.calz.trepart;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class TextAttachmentsTest {
    static int checks;
    interface Throwing {void run()throws Exception;}
    static void check(boolean value,String description){checks++;if(!value)throw new AssertionError(description);}
    static void rejects(Throwing f,String description)throws Exception{boolean failed=false;try{f.run();}catch(IOException|IllegalArgumentException expected){failed=true;}check(failed,description);}
    static JSONObject file(String name,String value)throws Exception{return TextAttachments.read(name,new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8)));}
    public static void main(String[] args)throws Exception{
        String content="# Förslag\n\nÅäö och en idé 🦊\n- Läs hela dokumentet.\nSLUTMARKÖR";
        JSONObject f=file("plan.MD","\ufeff"+content);
        check(f.getString("content").equals(content),"UTF-8, BOM and Swedish text preserved");
        JSONArray transcript=new JSONArray().put(new JSONObject().put("name","Du").put("content","Granska planen och föreslå förbättringar.").put("attachments",new JSONArray().put(f)));
        transcript=new JSONArray(transcript.toString()); // simulate persisted history after restart
        check(transcript.getJSONObject(0).getJSONArray("attachments").getJSONObject(0).getString("content").equals(content),"File survives local history serialization");
        ArrayList<ProviderApiTest.FakeConnection> calls=new ArrayList<>();
        ProviderApi api=new ProviderApi(url->{ProviderApiTest.FakeConnection c=new ProviderApiTest.FakeConnection(url,200,"{\"choices\":[{\"message\":{\"content\":\"Svar\"}}]}");calls.add(c);return c;});
        for(int i=0;i<4;i++){
            ArrayList<RouterConversation.Entry> entries=new ArrayList<>();for(int j=0;j<transcript.length();j++){JSONObject m=transcript.getJSONObject(j);entries.add(new RouterConversation.Entry(m.getString("name"),"",m.getString("content")));}
            RouterConversation.Context context=RouterConversation.context(entries,1,200); // force original question out after first speaker
            String prompt=TextAttachments.prompt(transcript,context.text,"AI "+i);
            JSONArray messages=new JSONArray().put(new JSONObject().put("role","user").put("content",prompt));
            ChatProvider p=i%2==0?ChatProvider.OPENROUTER:ChatProvider.VENICE;
            api.request(p,"/chat/completions",p.completion("test-model",messages,600),"test-only",()->false);
            JSONObject body=new JSONObject(calls.get(i).sent.toString("UTF-8"));String delivered=body.getJSONArray("messages").getJSONObject(0).getString("content");
            check(delivered.contains(content),"Speaker "+i+" receives entire original file");
            check(delivered.indexOf(content)==delivered.lastIndexOf(content),"File occurs once per request");
            check(delivered.contains("Granska planen och föreslå förbättringar."),"Original file question remains available after context clipping");
            if(i>0)check(delivered.contains("Svar från AI "+(i-1)),"Next speaker sees prior answer");
            transcript.put(new JSONObject().put("name","AI "+i).put("content","Svar från AI "+i));
        }
        String followup=TextAttachments.prompt(new JSONArray(transcript.toString()),"Du: Vad är viktigast?","AI 0");
        check(followup.contains(content)&&followup.contains("Vad är viktigast?"),"Follow-up retains document without reopening original URI");
        rejects(()->file("x.pdf",content),"Reject unsupported formats");
        rejects(()->file("x.md",""),"Reject empty files");
        rejects(()->file("x.txt","ab\u0000cd"),"Reject binary content with text extension");
        rejects(()->TextAttachments.read("x.md",new ByteArrayInputStream(new byte[]{(byte)0xc3,0x28})),"Reject invalid UTF-8 instead of silently corrupting text");
        rejects(()->TextAttachments.read("x.txt",new ByteArrayInputStream(new byte[TextAttachments.MAX_BYTES+1])),"Enforce byte limit while reading");
        rejects(()->file("big.md","x".repeat(60001)),"Reject oversized text without truncation");
        JSONArray full=new JSONArray().put(new JSONObject().put("attachments",new JSONArray().put(file("large.md","x".repeat(60000)))));
        TextAttachments.validate(full,new JSONArray());check(true,"Exact document character limit accepted");
        rejects(()->TextAttachments.validate(full,new JSONArray().put(file("extra.txt","y"))),"Total budget includes already attached files");
        JSONArray many=new JSONArray();for(int i=0;i<11;i++)many.put(file("a.md","x"));
        rejects(()->TextAttachments.validate(new JSONArray(),many),"Limit total file count");
        check(TextAttachments.documents(new JSONArray().put(new JSONObject().put("content","Text only"))).isEmpty(),"Old text-only conversations remain compatible");
        check(transcript.getJSONObject(0).getJSONArray("attachments").getJSONObject(0).getString("content").equals(content),"Context clipping never mutates stored file");
        JSONObject pasted=TextAttachments.fromText("Plan",content);
        check(pasted.getString("name").equals("Plan.txt"),"Pasted title becomes a document name");
        check(pasted.getString("content").equals(content),"Pasted text preserved exactly");
        check(TextAttachments.fromText("",content).getString("name").equals("Inklistrad text.txt"),"Unnamed paste has readable default");
        check(TextAttachments.fromText("Plan.md",content).getString("name").equals("Plan.md"),"Existing Markdown extension preserved");
        rejects(()->TextAttachments.fromText("Empty","   "),"Empty paste rejected");
        rejects(()->TextAttachments.fromText("Large","x".repeat(60001)),"Oversized shared or pasted text rejected");
        JSONArray docs=new JSONArray().put(pasted).put(file("Other.md","Other content"));
        JSONArray sharedHistory=new JSONArray().put(new JSONObject().put("content","Compare the documents").put("attachments",docs));
        String mixedPrompt=TextAttachments.prompt(sharedHistory,"Discussion","Reviewer");
        check(mixedPrompt.contains(content)&&mixedPrompt.contains("Other content"),"Pasted and file documents share same analysis path");
        System.out.println(checks+" file checks passed, including four sequential mixed-provider requests.");
    }
}
