package pt.ignispyro.drive;

/** Syntactic guards only. These methods do not authenticate a Google user or verify a token. */
final class GoogleAccountPolicy {
    private GoogleAccountPolicy(){}
    static boolean clientId(String value){
        return value!=null&&value.length()<=250&&value.matches("[0-9]{6,}-[A-Za-z0-9_\\-]{16,}\\.apps\\.googleusercontent\\.com");
    }
    static boolean challengeValue(String value){
        return value!=null&&value.matches("[A-Za-z0-9_\\-]{24,128}");
    }
    static boolean idTokenShape(String value){
        return value!=null&&value.length()<=8192&&value.matches("[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+");
    }
    static boolean driveToken(String value){
        return value!=null&&value.matches("[A-Za-z0-9_\\-]{24,256}");
    }
    static boolean firstParty(String configuredOrigin) {
        return configuredOrigin!=null&&"https://drive-qa.ignispyro.pt".equals(configuredOrigin.replaceAll("/+$",""));
    }
    static final class Epoch {
        private long generation=1;
        long current(){return generation;}
        void newSession(){++generation;}
        boolean isCurrent(long observed){return observed==generation;}
    }
}
