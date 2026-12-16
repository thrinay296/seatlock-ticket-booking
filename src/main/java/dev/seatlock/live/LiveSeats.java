package dev.seatlock.live;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.*;
import org.springframework.messaging.simp.config.*;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.web.socket.config.annotation.*;

@Configuration
@EnableWebSocketMessageBroker
public class LiveSeats implements WebSocketMessageBrokerConfigurer {
  @Override
  public void registerStompEndpoints(StompEndpointRegistry endpoints) {
    endpoints.addEndpoint("/live");
  }

  @Override
  public void configureMessageBroker(MessageBrokerRegistry registry) {
    registry.enableSimpleBroker("/topic");
  }

  @Override
  public void configureClientInboundChannel(ChannelRegistration registration) {
    registration.taskExecutor().corePoolSize(2).maxPoolSize(4).queueCapacity(200);
    registration.interceptors(
        new ChannelInterceptor() {
          @Override
          public Message<?> preSend(Message<?> message, MessageChannel channel) {
            var frame = StompHeaderAccessor.wrap(message);
            var command = frame.getCommand();
            if (command == StompCommand.SEND
                || command == StompCommand.SUBSCRIBE
                    && (frame.getDestination() == null
                        || !frame.getDestination().matches("/topic/shows/[1-9][0-9]{0,18}")))
              throw new MessageDeliveryException("Read-only seat channel");
            return message;
          }
        });
  }

  @Override
  public void configureWebSocketTransport(WebSocketTransportRegistration registry) {
    registry.setMessageSizeLimit(4096).setSendBufferSizeLimit(65536).setSendTimeLimit(5000);
  }
}
