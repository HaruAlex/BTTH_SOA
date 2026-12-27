package controllers;

import play.mvc.*;
import play.libs.Json;
import com.fasterxml.jackson.databind.node.ObjectNode;

public class HomeController extends Controller {

    public Result index() {
        return ok("Auth Service đang chạy!");
    }
    
    public Result health() {
        ObjectNode result = Json.newObject();
        result.put("status", "UP");
        result.put("service", "Auth Service");
        result.put("port", 9001);
        return ok(result);
    }
}