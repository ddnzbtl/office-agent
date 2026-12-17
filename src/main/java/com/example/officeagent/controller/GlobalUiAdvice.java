package com.example.officeagent.controller;

import com.example.officeagent.service.CurrentUserService;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.Map;

/**
 * 向所有页面注入当前登录用户信息，供侧栏注销区展示。
 */
@ControllerAdvice
public class GlobalUiAdvice {

    private final CurrentUserService currentUserService;

    public GlobalUiAdvice(CurrentUserService currentUserService) {
        this.currentUserService = currentUserService;
    }

    @ModelAttribute("currentUser")
    public Map<String, Object> currentUser() {
        return currentUserService.profile();
    }
}
