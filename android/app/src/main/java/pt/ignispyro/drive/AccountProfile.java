package pt.ignispyro.drive;

import java.util.Locale;

/** Display-only Credential Manager metadata; never persisted or sent. */
final class AccountProfile {
    final String name,email;
    AccountProfile(String name,String email){
        this.name=clean(name,72);
        String address=clean(email,254);
        this.email=address.indexOf('@')>0?address:"";
    }
    private static String clean(String value,int max){
        if(value==null)return "";
        String clean=value.replaceAll("[\\p{Cntrl}\\p{Cf}]","").trim();
        return clean.codePointCount(0,clean.length())>max?clean.substring(0,clean.offsetByCodePoints(0,max)):clean;
    }
    String initials(){
        StringBuilder chars=new StringBuilder();
        for(String word:name.split("\\s+")){
            if(word.isEmpty())continue;
            chars.appendCodePoint(word.codePointAt(0));
            if(chars.codePointCount(0,chars.length())==2)break;
        }
        String initials=chars.toString().toUpperCase(Locale.ROOT);
        return initials.codePointCount(0,initials.length())>2?initials.substring(0,initials.offsetByCodePoints(0,2)):initials;
    }
}