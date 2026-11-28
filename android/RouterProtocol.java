package se.calz.trepart;
import java.util.List;

final class RouterProtocol {
    static boolean chatModel(String id,List<String> endpoints) {
        if(id.isEmpty() || isBatchVariant(id))return false;
        return endpoints==null || endpoints.contains("/api/v1/chat/completions") || endpoints.contains("/chat/completions");
    }
    static String answer(Object content) {
        return content instanceof String?(String)content:"";
    }
    private static boolean isBatchVariant(String id){
        for(String variant:id.split(":"))if(variant.equalsIgnoreCase("batch"))return true;
        return false;
    }
}
