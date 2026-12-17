package com.example.officeagent.domain;

public class ChatRequest {

    private String sessionId;
    private String message;
    private String userEmpNo;

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getUserEmpNo() {
        return userEmpNo;
    }

    public void setUserEmpNo(String userEmpNo) {
        this.userEmpNo = userEmpNo;
    }
}
