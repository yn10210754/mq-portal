package io.github.mqportal.consumer.dto;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class ConsumeVerifyResultVO {

    private int received;

    private long elapsedMs;

    private List<VerifiedMessageVO> messages;
}
