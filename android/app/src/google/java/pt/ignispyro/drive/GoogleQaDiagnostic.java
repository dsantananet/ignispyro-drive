package pt.ignispyro.drive;

final class GoogleQaDiagnostic {
    private GoogleQaDiagnostic(){}
    static String http(String stage, Exception failure){
        String prefix="challenge".equals(stage)?"challenge":"exchange";
        int status=failure instanceof GoogleSessionService.Error?((GoogleSessionService.Error)failure).status:0;
        if(status>=100&&status<=599){
            String reason=((GoogleSessionService.Error)failure).reason;
            switch(reason){
                case "not_available":case "origin":case "client":case "invalid_request":case "rate_limit":
                case "challenge_expired":case "invalid_google_credential":case "unavailable":case "session_schema":
                    return prefix+".http_"+status+"."+reason;
                default:return prefix+".http_"+status;
            }
        }
        if(failure instanceof java.net.SocketTimeoutException)return prefix+".timeout";
        if(failure instanceof javax.net.ssl.SSLException)return prefix+".tls";
        if(failure instanceof java.net.UnknownHostException)return prefix+".dns";
        if(failure instanceof java.net.ConnectException)return prefix+".connect";
        if(failure instanceof java.io.IOException)return prefix+".io";
        return prefix+".unavailable";
    }
    static String credential(String type) {
        if(type==null)return "credential.other";
        switch(type){
            case "GetCredentialCancellationException":return "credential.cancelled";
            case "NoCredentialException":return "credential.none";
            case "GetCredentialProviderConfigurationException":return "credential.provider_config";
            case "GetCredentialUnsupportedException":return "credential.unsupported";
            case "GetCredentialInterruptedException":return "credential.interrupted";
            case "GetCredentialUnknownException":return "credential.unknown";
            case "unexpected_type":return "credential.type";
            case "parse":return "credential.parse";
            case "shape":return "credential.token_shape";
            case "expired":return "credential.challenge_expired";
            case "startup":return "credential.startup";
            default:return "credential.other";
        }
    }
    static String vault(Exception error){
        if(error instanceof java.security.GeneralSecurityException||error instanceof SecurityException)return "keystore.security";
        if(error instanceof java.io.IOException)return "keystore.io";
        if(error instanceof IllegalStateException)return "keystore.state";
        return "keystore.other";
    }
}
