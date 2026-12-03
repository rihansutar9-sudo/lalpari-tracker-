package com.lalpari;

import org.springframework.web.bind.annotation.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.nio.file.*;
import com.fasterxml.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api")
@CrossOrigin
public class TransitController {
    private final ObjectMapper mapper = new ObjectMapper();
    private final List<Map<String,Object>> stations = new CopyOnWriteArrayList<>();
    private final List<Map<String,Object>> routes = new CopyOnWriteArrayList<>();

    public TransitController() {
        try {
            Path p = Paths.get("data/network.json");
            if (Files.exists(p)) load(mapper.readValue(p.toFile(), Map.class));
        } catch (Exception e) { System.err.println("Could not load data/network.json: " + e.getMessage()); }
    }

    @SuppressWarnings("unchecked")
    private synchronized void load(Map<String,Object> data) {
        stations.clear(); routes.clear();
        stations.addAll((List<Map<String,Object>>) data.getOrDefault("stations", List.of()));
        routes.addAll((List<Map<String,Object>>) data.getOrDefault("routes", List.of()));
    }

    @GetMapping("/health")
    public Map<String,Object> health() {
        return Map.of("status","ok","stations",stations.size(),"routes",routes.size(),
                      "message","Dataset counts reflect only records currently loaded.");
    }

    @GetMapping("/network")
    public Map<String,Object> network() {
        return Map.of("stations",stations,"routes",routes);
    }

    @GetMapping("/stations")
    public List<Map<String,Object>> searchStations(
            @RequestParam(defaultValue="") String q,
            @RequestParam(defaultValue="") String district) {
        String query=q.toLowerCase(Locale.ROOT), dist=district.toLowerCase(Locale.ROOT);
        return stations.stream().filter(s ->
            (query.isBlank() || s.toString().toLowerCase(Locale.ROOT).contains(query)) &&
            (dist.isBlank() || Objects.toString(s.get("district"),"").toLowerCase(Locale.ROOT).equals(dist))
        ).toList();
    }

    @GetMapping("/routes")
    public List<Map<String,Object>> searchRoutes(
            @RequestParam(defaultValue="") String from,
            @RequestParam(defaultValue="") String to,
            @RequestParam(defaultValue="") String q) {
        String a=from.toLowerCase(Locale.ROOT), b=to.toLowerCase(Locale.ROOT), query=q.toLowerCase(Locale.ROOT);
        Map<String,Map<String,Object>> byId=new HashMap<>();
        for (Map<String,Object> s:stations) byId.put(Objects.toString(s.get("id"),""),s);

        return routes.stream().filter(r -> {
            String routeText=r.toString().toLowerCase(Locale.ROOT);
            if (!query.isBlank() && !routeText.contains(query)) return false;
            if (a.isBlank() && b.isBlank()) return true;
            List<Map<String,Object>> stops=(List<Map<String,Object>>)r.getOrDefault("stops",List.of());
            int ai=-1, bi=-1;
            for(int i=0;i<stops.size();i++){
                Map<String,Object> s=byId.get(Objects.toString(stops.get(i).get("station_id"),""));
                if(s==null) continue;
                String name=Objects.toString(s.get("name"),"").toLowerCase(Locale.ROOT);
                if(name.equals(a)) ai=i;
                if(name.equals(b)) bi=i;
            }
            return !a.isBlank() && !b.isBlank() ? ai>=0 && bi>ai :
                   !a.isBlank() ? ai>=0 : bi>=0;
        }).toList();
    }

    @PostMapping("/admin/import")
    public Map<String,Object> importNetwork(@RequestBody Map<String,Object> data) {
        load(data);
        try {
            Files.createDirectories(Paths.get("data"));
            mapper.writerWithDefaultPrettyPrinter().writeValue(Paths.get("data/network.json").toFile(), data);
            return Map.of("success",true,"stations",stations.size(),"routes",routes.size());
        } catch(Exception e) {
            return Map.of("success",false,"error",e.getMessage());
        }
    }
}
