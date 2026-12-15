package com.microshop.auth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

import java.util.TimeZone;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AuthServiceApplication {

    public static void main(String[] args) {
        // Windows trả về múi giờ "Asia/Saigon" (tên cũ). Postgres 18 không nhận tên này và từ chối kết nối,
        // nên đặt lại bằng tên chuẩn IANA trước khi mở bất kỳ kết nối DB nào.
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        SpringApplication.run(AuthServiceApplication.class, args);
    }
}
