package com.example.officeagent.service;

import com.example.officeagent.agent.RequestContext;
import com.example.officeagent.domain.Models;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class NotificationService {

    private final OfficeRepository repository;

    public NotificationService(OfficeRepository repository) {
        this.repository = repository;
    }

    public void notifyUser(String userEmpNo, String type, String title, String body,
                           String refType, String refId) {
        String emp = StringUtils.hasText(userEmpNo) ? userEmpNo : RequestContext.userEmpNo();
        if (!StringUtils.hasText(emp)) {
            emp = "E0001";
        }
        repository.insertNotification(emp, type, title, body, refType, refId);
    }

    public void notifyCurrent(String type, String title, String body, String refType, String refId) {
        notifyUser(RequestContext.userEmpNo(), type, title, body, refType, refId);
    }

    public List<Models.NotificationView> list(String userEmpNo, boolean unreadOnly, int limit) {
        return repository.listNotifications(userEmpNo, unreadOnly, limit);
    }

    public boolean markRead(long id, String userEmpNo) {
        return repository.markNotificationRead(id, userEmpNo);
    }

    public long unreadCount(String userEmpNo) {
        return repository.countUnreadNotifications(userEmpNo);
    }
}
