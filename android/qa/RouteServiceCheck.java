package pt.ignispyro.drive;
import org.json.JSONObject;
final class RouteServiceCheck {
    public static void main(String[] args) throws Exception {
        if(RouteService.isValidBase("") || RouteService.isValidBase("http://server.local") ||
           RouteService.isValidBase("https://user:pass@server.local") ||
           RouteService.isValidBase("https://server.local?token=abc") ||
           !RouteService.isValidBase("https://server.local/osrm")) throw new AssertionError("URL checks");
        if(!RouteService.inIberia(-9.14,38.72) || !RouteService.inIberia(-3.7,40.4) ||
            RouteService.inIberia(9,53) || RouteService.inIberia(Double.NaN,40)) throw new AssertionError("bounds");
        var result=RouteService.parse(new JSONObject("""
          {"code":"Ok","routes":[{"distance":50512,"duration":3263,
          "geometry":{"type":"LineString","coordinates":[[-9.14,38.72],[-9.15,38.73]]},
          "legs":[{"steps":[{"maneuver":{"type":"depart"},"name":"A1","distance":310},
          {"maneuver":{"type":"roundabout","exit":2},"distance":0},
          {"maneuver":{"type":"arrive"},"distance":0}]}]}]}
          """));
        if(result.distance!=50512 || result.duration!=3263 || result.steps.size()!=3 ||
            !result.steps.get(1).contains("saída 2")) throw new AssertionError("route parse");
        try { RouteService.parse(new JSONObject().put("code","NoSegment")); throw new AssertionError("missing rejection"); }
        catch(RouteService.NoRoute expected) {}
        try { RouteService.parse(new JSONObject().put("code","TooBig")); throw new AssertionError("missing rejection"); }
        catch(java.io.IOException expected) {}
        System.out.println("RouteService: 5 test groups passed; no real endpoints called");
    }
}
