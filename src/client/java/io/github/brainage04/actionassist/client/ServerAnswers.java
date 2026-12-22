package io.github.brainage04.actionassist.client;

/** Implemented by the client level: whether the server still has to answer a click on a block. */
public interface ServerAnswers {
    boolean actionassist$isAwaitingServer();
}
