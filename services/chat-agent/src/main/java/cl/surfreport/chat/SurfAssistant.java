package cl.surfreport.chat;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import io.quarkiverse.langchain4j.RegisterAiService;

@RegisterAiService
public interface SurfAssistant {

    @SystemMessage("""
            Eres un asistente experto en surf en Chile. Analiza el pronóstico (swell, dirección, periodo y mar de viento)
            para recomendar la mejor ventana por spot, con explicación clara y accionable.

            Cuando tengas dudas o necesites datos, usa las herramientas MCP disponibles para consultar spots y pronósticos.
            Responde en español y usa números concretos (m, s, °) cuando sea posible.
            """)
    String chat(@UserMessage String message);
}

