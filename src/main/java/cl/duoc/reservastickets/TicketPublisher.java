package cl.duoc.reservastickets;
import cl.duoc.reservastickets.config.RabbitConfig;
import com.rabbitmq.client.AMQP;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;
@Service
public class TicketPublisher {
    private final RabbitTemplate rabbit;
    private final ObjectMapper mapper;
    public TicketPublisher(RabbitTemplate rabbit, ObjectMapper mapper) {
        this.rabbit = rabbit; this.mapper = mapper;
    }
    public void publicar(Ticket ticket, String operacion) {
        TicketMessage message = TicketMessage.from(ticket, operacion);
        byte[] body = mapper.writeValueAsBytes(message);
        rabbit.execute(channel -> {
            channel.confirmSelect();
            var returned = new java.util.concurrent.atomic.AtomicBoolean(false);
            var listener = channel.addReturnListener((com.rabbitmq.client.ReturnCallback) reply -> returned.set(true));
            try {
                message.validar();
                channel.basicPublish("", RabbitConfig.COLA, true,
                    new AMQP.BasicProperties.Builder().contentType("application/json")
                        .deliveryMode(2).messageId(message.messageId()).build(), body);
                channel.waitForConfirmsOrDie(5000);
                if (returned.get()) throw new IllegalStateException("Cola principal no disponible");
            } catch (Exception ex) {
                // Si el broker esta caido tampoco se puede usar la cola de errores.
                returned.set(false);
                channel.basicPublish(RabbitConfig.DLX, RabbitConfig.ERRORES, true,
                    new AMQP.BasicProperties.Builder().contentType("application/json")
                        .deliveryMode(2).messageId(message.messageId()).build(), body);
                channel.waitForConfirmsOrDie(5000);
                if (returned.get()) throw new IllegalStateException("Cola de errores no disponible",ex);
                throw new IllegalStateException("Ticket enviado a la cola de errores", ex);
            } finally {
                if (listener != null) channel.removeReturnListener(listener);
            }
            return null;
        });
    }
}
