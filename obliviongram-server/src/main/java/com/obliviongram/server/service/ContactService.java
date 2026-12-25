package com.obliviongram.server.service;

import com.obliviongram.server.dao.ContactDao;
import com.obliviongram.shared.model.Contact;
import com.obliviongram.shared.model.User;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

/**
 * Contact list management service.
 */
public class ContactService {
    private final ContactDao contactDao;
    private final ChatService chatService;

    public ContactService(ContactDao contactDao, ChatService chatService) {
        this.contactDao = contactDao;
        this.chatService = chatService;
    }

    public List<Contact> listContacts(UUID ownerId) throws ServiceException {
        try {
            return contactDao.listContacts(ownerId);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public User addContact(UUID ownerId, String usernameOrId, String alias) throws ServiceException {
        User target = chatService.resolveUser(usernameOrId);
        if (target.getId().equals(ownerId)) {
            throw new ServiceException("INVALID_CONTACT", "Cannot add yourself as a contact.");
        }
        try {
            contactDao.addContact(ownerId, target.getId(), alias);
            return target;
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }

    public void removeContact(UUID ownerId, UUID contactUserId) throws ServiceException {
        try {
            contactDao.removeContact(ownerId, contactUserId);
        } catch (SQLException e) {
            throw new ServiceException("DB_ERROR", e.getMessage());
        }
    }
}
