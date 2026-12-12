package cl.duoc.reservastickets;
import cl.duoc.reservastickets.config.RabbitConfig;
import com.rabbitmq.client.*;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.connection.Connection;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.json.JsonMapper;
import java.sql.SQLException;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;
class TicketQueueTests {
    private final Channel channel=mock(Channel.class);
    private final Connection connection=mock(Connection.class);
    private final ConnectionFactory factory=mock(ConnectionFactory.class);
    private final OracleTicketStore store=mock(OracleTicketStore.class);
    private final JsonMapper mapper=JsonMapper.builder().build();
    private RabbitTemplate template() {
        when(factory.createConnection()).thenReturn(connection);
        when(connection.createChannel(anyBoolean())).thenReturn(channel);
        when(channel.isOpen()).thenReturn(true);
        return new RabbitTemplate(factory);
    }
    private TicketMessage message() {
        return new TicketMessage("mensaje-1","GENERAR","ticket-1",1L,2L,"usuario","ticket.pdf",null,null,"2026-12-12T12:00:00");
    }
    private GetResponse delivery(byte[] body) {
        return new GetResponse(new Envelope(7L,false,"","tickets.cola1"),new AMQP.BasicProperties(),body,0);
    }
    @Test void onlyAcknowledgesAfterDatabaseSave() throws Exception {
        var controller=new TicketQueueController(template(),store,mapper);
        when(channel.basicGet(RabbitConfig.COLA,false)).thenReturn(delivery(mapper.writeValueAsBytes(message())),(GetResponse)null);
        assertEquals(java.util.Map.of("guardados",1,"errores",0),controller.consumir(10));
        var order=inOrder(store,channel);
        order.verify(store).guardar(message());
        order.verify(channel).basicAck(7L,false);
        verify(channel,never()).basicNack(anyLong(),anyBoolean(),anyBoolean());
    }
    @Test void databaseFailureRejectsToDeadLetterQueue() throws Exception {
        var controller=new TicketQueueController(template(),store,mapper);
        when(channel.basicGet(RabbitConfig.COLA,false)).thenReturn(delivery(mapper.writeValueAsBytes(message())),null);
        doThrow(new SQLException("conexion no disponible")).when(store).guardar(any());
        assertEquals(java.util.Map.of("guardados",0,"errores",1),controller.consumir(10));
        verify(channel).basicNack(7L,false,false);
        verify(channel,never()).basicAck(anyLong(),anyBoolean());
    }
    @Test void malformedMessageIsRejectedWithoutDatabaseWrite() throws Exception {
        var controller=new TicketQueueController(template(),store,mapper);
        when(channel.basicGet(RabbitConfig.COLA,false)).thenReturn(delivery("no-json".getBytes()),(GetResponse)null);
        assertEquals(1,controller.consumir(10).get("errores"));
        verifyNoInteractions(store);
        verify(channel).basicNack(7L,false,false);
    }
    @Test void emptyQueueDoesNotWriteAnything() throws Exception {
        var controller=new TicketQueueController(template(),store,mapper);
        assertEquals(java.util.Map.of("guardados",0,"errores",0),controller.consumir(10));
        verifyNoInteractions(store);
    }
    @Test void producerUsesPersistentMessageAndConfirms() throws Exception {
        var publisher=new TicketPublisher(template(),mapper);
        Ticket ticket=new Ticket();ticket.id="ticket-1";ticket.reservaId=1L;ticket.eventoId=2L;ticket.usuario="usuario";
        publisher.publicar(ticket,"GENERAR");
        verify(channel).basicPublish(eq(""),eq(RabbitConfig.COLA),eq(true),argThat(p -> p.getDeliveryMode()==2 && p.getMessageId()!=null),any(byte[].class));
        verify(channel).waitForConfirmsOrDie(5000);
    }
    @Test void producerRoutesInvalidTicketToErrorQueueAndReportsFailure() throws Exception {
        var publisher=new TicketPublisher(template(),mapper);
        var error=assertThrows(org.springframework.amqp.AmqpException.class,()->publisher.publicar(new Ticket(),"GENERAR"));
        assertInstanceOf(IllegalStateException.class,error.getCause());
        verify(channel).basicPublish(eq(RabbitConfig.DLX),eq(RabbitConfig.ERRORES),eq(true),any(AMQP.BasicProperties.class),any(byte[].class));
    }
    @Test void rejectsUnboundedConsumption() {
        var controller=new TicketQueueController(template(),store,mapper);
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->controller.consumir(101));
        verifyNoInteractions(store);
    }
}
