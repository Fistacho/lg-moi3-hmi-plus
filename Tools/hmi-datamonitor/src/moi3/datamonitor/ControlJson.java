package moi3.datamonitor;

import java.math.BigDecimal;
import java.util.*;

/** Bounded JSON arguments. No evaluation, class names, scripts or executable expressions. */
final class ControlJson {
    private final String text;private int at,nodes;
    private ControlJson(String text){if(text.length()>8192)throw new IllegalArgumentException("Arguments exceed 8192 characters");this.text=text;}
    static List<?> arguments(String text){ControlJson parser=new ControlJson(text);Object value=parser.value(0);parser.space();
        if(parser.at!=text.length()||!(value instanceof List))throw new IllegalArgumentException("Use a JSON array, for example [true] or [1]");return (List<?>)value;}
    private void space(){while(at<text.length()&&Character.isWhitespace(text.charAt(at)))at++;}
    private char take(){if(at>=text.length())throw bad();return text.charAt(at++);}
    private IllegalArgumentException bad(){return new IllegalArgumentException("Invalid JSON at character "+at);}
    private Object value(int depth){if(depth>12||++nodes>256)throw new IllegalArgumentException("Arguments too complex");space();if(at>=text.length())throw bad();char c=text.charAt(at);
        if(c=='"')return string();
        if(c=='['){at++;List<Object> result=new ArrayList<Object>();space();if(at<text.length()&&text.charAt(at)==']'){at++;return result;}
            for(;;){result.add(value(depth+1));space();char separator=take();if(separator==']')return result;if(separator!=',')throw bad();}}
        if(c=='{'){at++;Map<String,Object> result=new LinkedHashMap<String,Object>();space();if(at<text.length()&&text.charAt(at)=='}'){at++;return result;}
            for(;;){space();if(at>=text.length()||text.charAt(at)!='"')throw bad();String key=string();space();if(take()!=':'||result.containsKey(key))throw bad();result.put(key,value(depth+1));space();char separator=take();if(separator=='}')return result;if(separator!=',')throw bad();}}
        for(String literal:new String[]{"true","false","null"})if(text.startsWith(literal,at)){at+=literal.length();return literal.equals("null")?null:Boolean.valueOf(literal);}
        int start=at;while(at<text.length()&&"-+0123456789.eE".indexOf(text.charAt(at))>=0)at++;
        String number=text.substring(start,at);if(!number.matches("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?"))throw bad();return new BigDecimal(number);
    }
    private String string(){if(take()!='"')throw bad();StringBuilder out=new StringBuilder();
        for(;;){char c=take();if(c=='"')return out.toString();if(c<32)throw bad();if(c=='\\'){char escaped=take();
            switch(escaped){case '"':case '\\':case '/':c=escaped;break;case 'b':c='\b';break;case 'f':c='\f';break;case 'n':c='\n';break;case 'r':c='\r';break;case 't':c='\t';break;
                case 'u':if(at+4>text.length())throw bad();try{c=(char)Integer.parseInt(text.substring(at,at+4),16);}catch(NumberFormatException error){throw bad();}at+=4;break;default:throw bad();}}
            out.append(c);}
    }
}
