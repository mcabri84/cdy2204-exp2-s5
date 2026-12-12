package cl.duoc.reservastickets;
import cl.duoc.reservastickets.config.RabbitConfig;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.*;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import tools.jackson.databind.json.JsonMapper;
import java.sql.SQLException;
import java.util.*;
/** Prueba explicita con broker real; el almacenamiento se simula y se declara como tal. */
public class QueueCloudProbe {
    public static void main(String[] args) throws Exception {
        var factory=new CachingConnectionFactory(System.getenv().getOrDefault("RABBITMQ_HOST","localhost"));
        factory.setUsername(System.getenv("RABBITMQ_DEFAULT_USER"));
        factory.setPassword(System.getenv("RABBITMQ_DEFAULT_PASS"));
        var mapper=JsonMapper.builder().build();
        var rabbit=new RabbitTemplate(factory);
        var admin=new RabbitAdmin(factory);
        try(var context=new AnnotationConfigApplicationContext(RabbitConfig.class)) {
            context.getBeansOfType(Exchange.class).values().forEach(admin::declareExchange);
            context.getBeansOfType(org.springframework.amqp.core.Queue.class).values().forEach(admin::declareQueue);
            context.getBeansOfType(Binding.class).values().forEach(admin::declareBinding);
            var rows=new HashMap<String,TicketMessage>();
            var store=new OracleTicketStore("","","",mapper) {
                @Override public void guardar(TicketMessage m) throws SQLException {m.validar();rows.putIfAbsent(m.messageId(),m);}
            };
            var controller=new TicketQueueController(rabbit,store,mapper);
            if (controller.estado().values().stream().anyMatch(v -> v!=0)) throw new IllegalStateException("Prueba requiere colas vacias");
            var publisher=new TicketPublisher(rabbit,mapper);
            Ticket t=new Ticket(); t.id=UUID.randomUUID().toString();t.reservaId=1L;t.eventoId=1L;t.usuario="prueba-broker-s8";
            publisher.publicar(t,"GENERAR");
            if(controller.estado().get("cola1")!=1) throw new AssertionError("Publicacion real no visible");
            var result=controller.consumir(1);
            if(result.get("guardados")!=1 || rows.size()!=1) throw new AssertionError("Consumo real no completado");
            try { publisher.publicar(new Ticket(),"GENERAR");throw new AssertionError("Ticket invalido aceptado"); }
            catch(org.springframework.amqp.AmqpException expected) {}
            for(int i=0;i<20 && controller.estado().get("cola2")!=1;i++) Thread.sleep(100);
            if(controller.estado().get("cola2")!=1) throw new AssertionError("Cola de errores no recibio ticket invalido");
            rabbit.receive(RabbitConfig.ERRORES);
            rabbit.send(RabbitConfig.COLA,new Message("mensaje-no-json".getBytes(),new MessageProperties()));
            var failed=controller.consumir(1);
            if(failed.get("errores")!=1) throw new AssertionError("Mensaje malformado no rechazado");
            for(int i=0;i<20 && controller.estado().get("cola2")!=1;i++) Thread.sleep(100);
            if(controller.estado().get("cola2")!=1) throw new AssertionError("DLX no recibio mensaje malformado");
            var error=rabbit.receive(RabbitConfig.ERRORES);
            if(error==null || !new String(error.getBody()).equals("mensaje-no-json")) throw new AssertionError("DLX altero el cuerpo");
            System.out.println(mapper.writeValueAsString(Map.of("fecha",java.time.Instant.now().toString(),"rabbitmq","real Docker EC2", "oracle","simulado; pendiente conexion Oracle Cloud", "publicacionConfirmada",true,"consumoConAck",true,"ticketInvalidoCola2",true,"mensajeMalformadoDLX",true,"colasFinales",controller.estado())));
        } finally {factory.destroy();}
    }
}
