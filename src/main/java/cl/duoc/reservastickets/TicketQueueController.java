package cl.duoc.reservastickets;
import cl.duoc.reservastickets.config.RabbitConfig;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import java.util.Map;
@RestController
@RequestMapping("/api/colas")
public class TicketQueueController {
    private final RabbitTemplate rabbit;
    private final OracleTicketStore store;
    private final ObjectMapper mapper;
    public TicketQueueController(RabbitTemplate rabbit, OracleTicketStore store, ObjectMapper mapper) {
        this.rabbit=rabbit; this.store=store; this.mapper=mapper;
    }
    @PostMapping("/consumir")
    public Map<String,Integer> consumir(@RequestParam(defaultValue="10") int limite) {
        if (limite<1 || limite>100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Limite entre 1 y 100");
        return rabbit.execute(channel -> {
            int guardados=0, errores=0;
            for (int i=0;i<limite;i++) {
                var delivery=channel.basicGet(RabbitConfig.COLA,false);
                if (delivery==null) break;
                try {
                    TicketMessage message=mapper.readValue(delivery.getBody(),TicketMessage.class);
                    store.guardar(message);
                } catch (Exception ex) {
                    channel.basicNack(delivery.getEnvelope().getDeliveryTag(),false,false);
                    errores++;
                    continue;
                }
                channel.basicAck(delivery.getEnvelope().getDeliveryTag(),false);
                guardados++;
            }
            return Map.of("guardados",guardados,"errores",errores);
        });
    }
    @GetMapping("/estado")
    public Map<String,Integer> estado() {
        return rabbit.execute(channel -> Map.of("cola1",channel.queueDeclarePassive(RabbitConfig.COLA).getMessageCount(),
            "cola2",channel.queueDeclarePassive(RabbitConfig.ERRORES).getMessageCount()));
    }
}
