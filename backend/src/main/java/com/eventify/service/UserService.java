package com.eventify.service;

import com.eventify.dto.response.PageResponse;
import com.eventify.dto.response.UserDto;
import com.eventify.entity.Role;
import com.eventify.entity.User;
import com.eventify.exception.NotFoundException;
import com.eventify.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * User administration logic (PRD §8.3 — Users).
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of(
            "name", "email", "role", "rollNumber", "department",
            "yearOfStudy", "active", "createdAt"
    );

    private final UserRepository userRepository;
    private final UserMapper userMapper;

    @Transactional(readOnly = true)
    public PageResponse<UserDto> list(Role role, String q, Pageable pageable) {
        Pageable effectivePageable = sanitizePageable(pageable);

        boolean hasQuery = q != null && !q.isBlank();
        String pattern = hasQuery
                ? "%" + q.trim().toLowerCase(Locale.ROOT) + "%"
                : null;

        Page<User> users;
        if (role != null && hasQuery) {
            users = userRepository.searchByRoleAndQuery(role, pattern, effectivePageable);
        } else if (role != null) {
            users = userRepository.findByRole(role, effectivePageable);
        } else if (hasQuery) {
            users = userRepository.searchByQuery(pattern, effectivePageable);
        } else {
            users = userRepository.findAll(effectivePageable);
        }

        return PageResponse.from(users.map(userMapper::toDto));
    }

    @Transactional
    public UserDto updateRole(Long id, Role role) {
        User user = findUser(id);
        user.setRole(role);
        return userMapper.toDto(user);
    }

    @Transactional
    public UserDto updateActive(Long id, boolean active) {
        User user = findUser(id);
        user.setActive(active);
        return userMapper.toDto(user);
    }

    private User findUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found: " + id));
    }

    private Pageable sanitizePageable(Pageable pageable) {
        int pageNumber = Math.max(pageable.getPageNumber(), 0);
        int pageSize = pageable.getPageSize();
        if (pageSize <= 0) {
            pageSize = DEFAULT_PAGE_SIZE;
        }
        pageSize = Math.min(pageSize, MAX_PAGE_SIZE);

        return PageRequest.of(pageNumber, pageSize, sanitizeSort(pageable.getSort()));
    }

    private Sort sanitizeSort(Sort sort) {
        if (sort == null || sort.isUnsorted()) {
            return Sort.by(Sort.Direction.ASC, "name");
        }

        List<Sort.Order> orders = sort.stream()
                .filter(order -> ALLOWED_SORT_PROPERTIES.contains(order.getProperty()))
                .toList();

        return orders.isEmpty()
                ? Sort.by(Sort.Direction.ASC, "name")
                : Sort.by(orders.toArray(Sort.Order[]::new));
    }
}
