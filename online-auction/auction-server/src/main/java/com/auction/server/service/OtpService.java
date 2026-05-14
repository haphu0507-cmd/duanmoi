package com.auction.server.service;

import com.auction.common.exception.BusinessException;
import com.auction.common.exception.ValidationException;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ============================================================
 * Class OtpService
 * ============================================================
 * Nhiệm vụ:
 * 1. Sinh mã OTP ngẫu nhiên (6 chữ số).
 * 2. Lưu trữ OTP trong bộ nhớ tạm (in-memory) với thời gian hết hạn (ví dụ: 5 phút).
 * 3. Gửi OTP qua EmailService.
 * 4. Xác thực mã OTP người dùng nhập vào.
 * 
 * Sử dụng ConcurrentHashMap để đảm bảo an toàn luồng (Thread-safe)
 * khi có nhiều request lấy OTP cùng lúc.
 * ============================================================
 */
public class OtpService {

  // Thời gian sống của OTP (Phút)
  private static final int OTP_EXPIRY_MINUTES = 5;

  private static final OtpService INSTANCE = new OtpService();

  public static OtpService getInstance() {
    return INSTANCE;
  }

  private OtpService() {}

  // Map lưu trữ: Email -> Mã OTP
  private final Map<String, String> otpStore = new ConcurrentHashMap<>();
  
  // Map lưu trữ: Email -> Thời gian hết hạn
  private final Map<String, LocalDateTime> expiryStore = new ConcurrentHashMap<>();

  private final Random random = new Random();

  /**
   * Sinh mã OTP 6 số ngẫu nhiên.
   */
  private String generateRandomOtp() {
    int number = 100000 + random.nextInt(900000); // Sinh số từ 100000 đến 999999
    return String.valueOf(number);
  }

  /**
   * Tạo OTP mới, lưu vào bộ nhớ, và gửi email cho người dùng.
   *
   * @param email    Email người nhận
   * @param fullName Họ tên người nhận
   * @return Mã OTP đã tạo (dùng để gửi về Client trong dev mode)
   */
  public String generateAndSendOtp(String email, String fullName) {
    if (email == null || email.isBlank()) throw ValidationException.required("Email");

    String otp = generateRandomOtp();
    LocalDateTime expiryTime = LocalDateTime.now().plusMinutes(OTP_EXPIRY_MINUTES);

    otpStore.put(email, otp);
    expiryStore.put(email, expiryTime);

    System.out.println("[OtpService] Mã OTP: " + otp + " cho email: " + email);

    String subject = "Mã xác nhận Đăng ký tài khoản - Online Auction";
    String body = "Xin chào " + (fullName != null ? fullName : "") + ",\n\n"
        + "Mã OTP của bạn là:\n\n"
        + "       " + otp + "\n\n"
        + "Mã có hiệu lực trong " + OTP_EXPIRY_MINUTES + " phút.";

    EmailService.sendEmailAsync(email, subject, body);
    
    return otp;
  }

  /**
   * Kiểm tra mã OTP do user nhập.
   *
   * @param email Email đăng ký
   * @param otp   Mã OTP user nhập
   * @throws IllegalArgumentException nếu mã sai, không tồn tại hoặc hết hạn
   */
  public void verifyOtp(String email, String otp) {
    if (email == null || otp == null) throw ValidationException.missingPayload();

    String storedOtp = otpStore.get(email);
    LocalDateTime expiryTime = expiryStore.get(email);

    if (storedOtp == null || expiryTime == null) {
      throw BusinessException.otpNotRequested();
    }

    if (LocalDateTime.now().isAfter(expiryTime)) {
      // Xoá mã đã hết hạn
      otpStore.remove(email);
      expiryStore.remove(email);
      throw BusinessException.otpExpired();
    }

    if (!storedOtp.equals(otp)) {
      throw BusinessException.otpInvalid();
    }

    // Xác thực thành công -> Xoá mã khỏi bộ nhớ để tránh dùng lại (One-Time)
    otpStore.remove(email);
    expiryStore.remove(email);
    System.out.println("[OtpService] Xác thực OTP thành công cho email: " + email);
  }
}
