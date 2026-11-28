package se.calz.trepart;
import java.util.*;
public class RouterProtocolTest {
    static int failed=0, passed=0;
    static void check(boolean yes,String description){if(!yes){failed++;System.out.println("FAIL: "+description);}else passed++;}
    public static void main(String[] args){
        check(!RouterProtocol.chatModel("mistralai/codestral-2508:batch",null),"Batch variant from screenshot must not be selectable, even in old cached catalog");
        check(!RouterProtocol.chatModel("example/batch",Arrays.asList("/api/v1/batches")),"Reject models supporting only batch endpoint");
        check(RouterProtocol.chatModel("example/chat",Arrays.asList("/api/v1/chat/completions")),"Keep supported chat model");
        check(RouterProtocol.chatModel("example/legacy",null),"Missing endpoint metadata stays compatible except known batch variants");
        check(!RouterProtocol.chatModel("example/none",Collections.emptyList()),"Explicit empty endpoint set is not chat compatible");
        Object jsonNull=new Object(){public String toString(){return "null";}};
        check(RouterProtocol.answer(jsonNull).isEmpty(),"JSON null sentinel must not become a visible answer");
        check(RouterProtocol.answer(null).isEmpty(),"Missing content is empty");
        check(RouterProtocol.answer("Hej!").equals("Hej!"),"Preserve normal text");
        check(RouterProtocol.answer("null").equals("null"),"An actual string is not JSON null");
        System.out.println(passed+" passed, "+failed+" failed.");if(failed>0)System.exit(1);
    }
}
