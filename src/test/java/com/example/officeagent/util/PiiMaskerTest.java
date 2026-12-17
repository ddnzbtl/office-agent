package com.example.officeagent.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PiiMaskerTest {
    @Test
    void testMaskBankCardAndMobile(){
        String input = "手机号13812345678，银行卡6222021234567890123";
        String result = PiiMasker.mask(input);
        System.out.println("脱敏后："+result);
        assertEquals("手机号138****5678，银行卡6222********0123", result);
    }

}
