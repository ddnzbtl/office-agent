package com.example.officeagent.controller;

import com.example.officeagent.service.CurrentUserService;
import com.example.officeagent.service.NotificationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final CurrentUserService currentUserService;

    public NotificationController(NotificationService notificationService,
                                  CurrentUserService currentUserService) {
        this.notificationService = notificationService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public Object list(@RequestParam(required = false) String userEmpNo,
                       @RequestParam(defaultValue = "false") boolean unreadOnly,
                       @RequestParam(defaultValue = "30") int limit) {
        String emp = currentUserService.resolveEmpNo(userEmpNo);
        return notificationService.list(emp, unreadOnly, Math.min(limit, 100));
    }

    @GetMapping("/unread-count")
    public Map<String, Object> unreadCount(@RequestParam(required = false) String userEmpNo) {
        String emp = currentUserService.resolveEmpNo(userEmpNo);
        return Map.of("userEmpNo", emp, "count", notificationService.unreadCount(emp));
    }

    @PostMapping("/{id}/read")
    public Map<String, Object> markRead(@PathVariable long id,
                                        @RequestParam(required = false) String userEmpNo) {
        String emp = currentUserService.resolveEmpNo(userEmpNo);
        boolean ok = notificationService.markRead(id, emp);
        return Map.of("id", id, "ok", ok);
    }
}
