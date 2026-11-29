package io.github.mqportal.consumer.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ConsumeVerifyRequest {

    @NotBlank
    private String topic;

    @NotBlank
    private String group;

    @Min(1)
    @Max(100)
    private int maxMessages = 10;

    @Min(3)
    @Max(60)
    private int timeoutSeconds = 10;
}
