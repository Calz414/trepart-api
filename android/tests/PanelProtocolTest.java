package se.calz.trepart;
import org.json.*;
import java.util.*;

public class PanelProtocolTest {
    static int checks;
    static void check(boolean ok,String name){checks++;if(!ok)throw new AssertionError(name);}
    public static void main(String[] args)throws Exception {
        JSONObject question=new JSONObject().put("content","Vilket alternativ håller?").put("attachments",new JSONArray().put(new JSONObject().put("name","underlag.md").put("content","Hela dokumentet åäö")));
        String input=PanelProtocol.question(question);
        JSONArray first=PanelProtocol.prompt(input,null,new Random(0));
        check(first.length()==2,"Only system and current question");
        check(first.toString().contains("Hela dokumentet åäö"),"Complete attachment");
        check(first.toString().contains("Vilket alternativ håller?"),"Question retained");
        List<String> answers=new ArrayList<>(Arrays.asList("Förslag ett","Förslag två","Förslag tre"));
        String second=PanelProtocol.prompt(input,null,new Random(1)).toString();
        check(second.equals(first.toString()),"Independent members receive identical prompts");
        check(!second.contains("Förslag ett"),"Member never sees prior answer");
        String verdict=PanelProtocol.prompt(input,answers,new Random(0)).getJSONObject(1).getString("content");
        for(String answer:answers)check(verdict.contains(answer),"All answers reach judge intact");
        check(verdict.contains("Svar A")&&verdict.contains("Svar C"),"Anonymous labels");
        check(verdict.contains("Hela dokumentet åäö"),"Judge sees attachment");
        check(answers.get(0).equals("Förslag ett"),"Shuffle does not mutate originals");
        check(!verdict.equals(PanelProtocol.prompt(input,answers,new Random(4096)).getJSONObject(1).getString("content")),"Order varies by random seed");
        boolean rejected=false;try{PanelProtocol.prompt(input,Collections.singletonList("one"),new Random());}catch(IllegalArgumentException e){rejected=true;}check(rejected,"Incomplete panel rejected");
        rejected=false;try{PanelProtocol.prompt("x".repeat(PanelProtocol.MAX_CHARS),null,new Random());}catch(IllegalArgumentException e){rejected=true;}check(rejected,"Oversized question rejected, never truncated");
        rejected=false;try{PanelProtocol.prompt(input,Arrays.asList("x".repeat(PanelProtocol.MAX_CHARS),"two"),new Random());}catch(IllegalArgumentException e){rejected=true;}check(rejected,"Oversized synthesis rejected, never truncated");
        for(ChatProvider provider:ChatProvider.ALL){JSONObject request=provider.completion("selected-model",PanelProtocol.prompt(input,answers,new Random(0)),600);check(request.getString("model").equals("selected-model"),"Chosen judge model routed");check(request.getJSONArray("messages").getJSONObject(1).getString("content").equals(verdict),"Provider receives anonymous payload");}
        System.out.println("PanelProtocolTest: "+checks+" checks passed");
    }
}
