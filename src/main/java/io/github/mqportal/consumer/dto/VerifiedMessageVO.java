package io.github.mqportal.consumer.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class VerifiedMessageVO {

    private String msgId;

    private String keys;

    private Integer queueId;

    private Long queueOffset;

    private String bodyPreview;
}
