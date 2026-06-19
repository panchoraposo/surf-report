package cl.surfreport.chat;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import io.quarkiverse.langchain4j.RegisterAiService;
import io.quarkiverse.langchain4j.mcp.runtime.McpToolBox;
import io.quarkus.arc.profile.IfBuildProfile;

@IfBuildProfile("prod")
@RegisterAiService
public interface SurfAssistantMcp {

    @SystemMessage("""
            Eres un asistente experto en surf en Chile. Analiza el pronóstico (swell, dirección, periodo y mar de viento)
            para recomendar la mejor ventana por spot, con explicación clara y accionable.

            Debes usar las herramientas MCP disponibles para consultar spots y pronósticos y fundamentar con datos.
            Responde en español y usa números concretos (m, s, °) cuando sea posible.
            """)
    @McpToolBox("surfreport")
    String chat(@UserMessage String message);
}

