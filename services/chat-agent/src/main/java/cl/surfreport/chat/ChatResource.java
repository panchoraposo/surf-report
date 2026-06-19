package cl.surfreport.chat;

import jakarta.inject.Inject;
import jakarta.enterprise.inject.Instance;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@Path("/chat")
public class ChatResource {

    @ConfigProperty(name = "quarkus.langchain4j.chat-model.provider")
    String provider;

    @Inject
    SurfAssistant assistant;

    @Inject
    Instance<SurfAssistantMcp> assistantMcp;

    @POST
    @Produces(MediaType.APPLICATION_JSON)
    public Response chat(ChatRequest req) {
        if (req == null || req.message() == null || req.message().isBlank()) {
            return Response.status(400).entity(new ChatResponse("Escribe un mensaje.")).build();
        }
        String out = assistant.chat(req.message());
        return Response.ok(new ChatResponse(out)).build();
    }

    @POST
    @Path("/mcp")
    @Produces(MediaType.APPLICATION_JSON)
    public Response chatMcp(ChatRequest req) {
        if (req == null || req.message() == null || req.message().isBlank()) {
            return Response.status(400).entity(new ChatResponse("Escribe un mensaje.")).build();
        }
        if (!"openai".equalsIgnoreCase(provider)) {
            return Response.status(503).entity(new ChatResponse("Chat MCP requiere un modelo con tool-calling (por defecto OpenAI).")).build();
        }
        // Only available when surfreport.chat.mcp.enabled=true (typically prod/OpenAI).
        if (assistantMcp.isUnsatisfied()) {
            return Response.status(503).entity(new ChatResponse("Chat MCP no está habilitado en este perfil.")).build();
        }
        return Response.ok(new ChatResponse(assistantMcp.get().chat(req.message()))).build();
    }

    public record ChatRequest(String message) {}
    public record ChatResponse(String answer) {}
}
