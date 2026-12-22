package pt.ignispyro.drive;

final class GoogleQaDiagnostic {
    private GoogleQaDiagnostic(){}
    static String http(String stage, Exception failure){
        String prefix="challenge".equals(stage)?"challenge":"exchange";
        int status=failure instanceof GoogleSessionService.Error?((GoogleSessionService.Error)failure).status:0;
        switch(status){
            case 400: case 401: case 403: case 404: case 409: case 429: case 500: case 502: case 503:
                String reason=((GoogleSessionService.Error)failure).reason;
                switch(reason){
                    case "not_available":case "origin":case "client":case "invalid_request":case "rate_limit":
                    case "challenge_expired":case "invalid_google_credential":case "unavailable":
                        return prefix+".http_"+status+"."+reason;
                    default:return prefix+".http_"+status;
                }
            default:
                return prefix+(failure instanceof java.net.SocketTimeoutException?".timeout":".unavailable");
        }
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
