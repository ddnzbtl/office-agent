package com.example.officeagent.tool;

import com.example.officeagent.agent.StepLogContext;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;
@Component
public class DemoTimeTool {
    @Tool(description = "查询当前服务器时间和今天是星期几。用户问现在几点、今天几号时调用")
    public String getCurrentTime(){
        return StepLogContext.run("getCurrentTime","none",()->{
            String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH"));
            return "当前时间："+ now;
        });
    }

}
