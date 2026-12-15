package com.jin.everyonesplaylist.domain.user.service;

import com.jin.everyonesplaylist.domain.user.dto.request.UserCreateRequest;
import com.jin.everyonesplaylist.domain.user.dto.request.UserUpdateRequest;
import com.jin.everyonesplaylist.domain.user.dto.response.UserDto;
import com.jin.everyonesplaylist.domain.user.entity.User;
import com.jin.everyonesplaylist.domain.user.exception.UserErrorCode;
import com.jin.everyonesplaylist.domain.user.exception.UserException;
import com.jin.everyonesplaylist.domain.user.repository.UserRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;

  @Transactional
  public UserDto signUp(UserCreateRequest request) {
    if(userRepository.existsByEmail(request.email())) {
      throw new UserException(UserErrorCode.EMAIL_ALREADY_EXISTS);
    }
    String encodedPassword = passwordEncoder.encode(request.password());
    User user = User.createUser(request.name(), request.email(), encodedPassword);
    User saved = userRepository.save(user);
    return UserDto.from(saved);
  }

  public UserDto getUser(UUID userId) {
    User user = findUserOrThrow(userId);
    return UserDto.from(user);
  }

  @Transactional
  public UserDto updateProfile(UUID targetUserId, UserUpdateRequest request, MultipartFile image) {
    User user = findUserOrThrow(targetUserId);

    String imageUrl = user.getProfileImageUrl();
    final String oldImageUrl = user.getProfileImageUrl();

    if(imageUrl != null && !image.isEmpty()) {
      // TODO: 새로운 이미지 업로드 수행
    }

    user.updateProfiles(request.name(), imageUrl);

    return UserDto.from(user);
  }

  private User findUserOrThrow(UUID userId) {
    return userRepository.findById(userId)
        .orElseThrow(() -> new UserException(UserErrorCode.USER_NOT_FOUND));
  }
}
