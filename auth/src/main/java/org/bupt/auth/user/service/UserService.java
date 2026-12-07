package org.bupt.auth.user.service;

import org.bupt.auth.user.entity.User;
import org.bupt.auth.user.repository.UserRepository;
import org.bupt.auth.common.exception.BusinessException;
import org.bupt.auth.common.exception.ErrorCode;
import org.springframework.stereotype.Service;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public User findByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.INVALID_CREDENTIALS)
                );
    }

    public User findById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() ->
                        new BusinessException(ErrorCode.UNAUTHORIZED)
                );
    }
}
