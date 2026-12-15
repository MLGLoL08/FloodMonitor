package com.example.floodmonitor.grpc;

import io.grpc.Server;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration
class GrpcConfiguration {
    @Bean(destroyMethod = "shutdown")
    ExecutorService streamExecutor() {
        return Executors.newFixedThreadPool(4);
    }

    @Bean(destroyMethod = "shutdownNow")
    Server grpcServer(FloodGrpcService service, @Value("${grpc.address}") String address,
                      @Value("${grpc.port}") int port) throws IOException {
        return NettyServerBuilder.forAddress(new InetSocketAddress(address, port))
                .addService(service).build().start();
    }
}
