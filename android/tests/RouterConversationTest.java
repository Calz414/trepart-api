package se.calz.trepart;

import java.util.*;

/** Run with tests/run.sh; no Android runtime or real API key needed. */
public final class RouterConversationTest {
    static int checks;
    static void check(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
    static RouterConversation.Entry entry(String name,String content){return new RouterConversation.Entry(name,"",content);}
    static void rejects(Runnable action){boolean rejected=false;try{action.run();}catch(IllegalArgumentException expected){rejected=true;}check(rejected,"Expected input rejection");}
    public static void main(String[] args){
        List<RouterConversation.Entry> history=new ArrayList<>();
        history.add(entry("Du","Granska idén."));
        history.add(new RouterConversation.Entry("Kritikern","provider/model-a","Det saknas belägg."));
        RouterConversation.Context first=RouterConversation.context(history,40,16000);
        check(first.omitted==0,"Short history must remain complete");
        check(first.text.contains("Kritikern [provider/model-a]:\nDet saknas belägg."),"Preserve speaker and model identity");
        check(first.text.indexOf("Granska idén.")<first.text.indexOf("Det saknas belägg."),"Preserve chronology");
        history.add(entry("Idésprutan","Vi kan testa det."));
        RouterConversation.Context next=RouterConversation.context(history,40,16000);
        check(next.text.contains("Vi kan testa det."),"Next speaker must see preceding answer");
        RouterConversation.Context last=RouterConversation.context(history,1,16000);
        check(last.omitted==2&&!last.text.contains("Det saknas belägg."),"Message limit removes older messages");
        check(last.text.contains("utelämnats"),"Tell model when context is incomplete");
        int exact=history.get(2).text().length()+2;
        RouterConversation.Context bounded=RouterConversation.context(history,40,exact);
        check(bounded.omitted==2&&bounded.text.contains("Vi kan testa det."),"Character limit keeps whole latest message");
        rejects(()->RouterConversation.context(history,40,exact-1));
        rejects(()->RouterConversation.context(new ArrayList<>(),40,16000));
        check(history.size()==3,"Context clipping must not delete stored history");
        String sys=RouterConversation.system("Kritikern","Granska antaganden.","Moderator, Kritikern, Idésprutan, Sammanfattaren");
        check(sys.contains("Du är Kritikern")&&sys.contains("Granska antaganden."),"Participant identity and role must reach model");
        check(sys.contains("Sammanfattaren"),"All participants must be represented");
        check(RouterConversation.system("AI 1","","AI 1").contains("självständigt perspektiv"),"Empty role has useful default");
        System.out.println(checks+" checks passed.");
    }
}
