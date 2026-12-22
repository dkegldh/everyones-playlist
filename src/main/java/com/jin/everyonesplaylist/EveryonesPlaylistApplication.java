package com.jin.everyonesplaylist;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class EveryonesPlaylistApplication {

  public static void main(String[] args) {
    SpringApplication.run(EveryonesPlaylistApplication.class, args);
  }

}
