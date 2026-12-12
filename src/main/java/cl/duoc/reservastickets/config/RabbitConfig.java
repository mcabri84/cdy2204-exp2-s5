package cl.duoc.reservastickets.config;
import org.springframework.amqp.core.*;
import org.springframework.context.annotation.*;
@Configuration
public class RabbitConfig {
    public static final String COLA = "tickets.cola1";
    public static final String ERRORES = "tickets.cola2";
    public static final String DLX = "tickets.errores";
    @Bean Queue ticketsQueue() {
        return QueueBuilder.durable(COLA).deadLetterExchange(DLX)
            .deadLetterRoutingKey(ERRORES).build();
    }
    @Bean Queue errorsQueue() { return QueueBuilder.durable(ERRORES).build(); }
    @Bean DirectExchange errorsExchange() { return new DirectExchange(DLX, true, false); }
    @Bean Binding errorsBinding() { return BindingBuilder.bind(errorsQueue()).to(errorsExchange()).with(ERRORES); }
}
