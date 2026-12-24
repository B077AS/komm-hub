package com.kommhub;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class KommApplication {
	public static void main(String[] args) {
		shareProcessorFairly();
		SpringApplication.run(KommApplication.class, args);
	}

	/**
	 * Virtual threads run on as many real ones as there are processors, and unlike real ones they are never interrupted
	 * to let others run. On a one-processor VPS a single long computation would hold up everybody's pings and messages;
	 * with a few real threads the operating system divides the processor between them. Must run before the first virtual
	 * thread is started; an explicit setting is respected.
	 */
	private static void shareProcessorFairly() {
		String key = "jdk.virtualThreadScheduler.parallelism";
		if (System.getProperty(key) == null) {
			System.setProperty(key, String.valueOf(Math.max(4, Runtime.getRuntime().availableProcessors())));
		}
	}
}
