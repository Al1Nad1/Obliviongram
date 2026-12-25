package com.obliviongram.server.handler;

import com.obliviongram.server.net.ClientSession;
import com.obliviongram.server.service.ServiceException;
import com.obliviongram.shared.protocol.Packet;

/**
 * Strategy / Command pattern interface for handling a single RequestType.
 */
@FunctionalInterface
public interface CommandHandler {
    Packet handle(ClientSession session, Packet request) throws ServiceException;
}
