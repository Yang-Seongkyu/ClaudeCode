package com.example.app.customer;

import com.example.app.project.ProjectRepository;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Business logic for customers (고객사). A customer that projects point to can't be deleted. */
@Service
@Transactional
public class CustomerService {

    private final CustomerRepository customers;
    private final ProjectRepository projects;

    public CustomerService(CustomerRepository customers, ProjectRepository projects) {
        this.customers = customers;
        this.projects = projects;
    }

    @Transactional(readOnly = true)
    public List<Customer> findAll() {
        return customers.findAll(Sort.by("name"));
    }

    @Transactional(readOnly = true)
    public Customer findById(Long id) {
        return customers.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "고객사 " + id + "을(를) 찾을 수 없습니다."));
    }

    public Customer create(CustomerRequest request) {
        if (!request.hasName()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "고객사 이름을 입력해 주세요.");
        }
        String name = request.name().trim();
        requireUnusedName(name);
        return customers.save(new Customer(name, blankToNull(request.businessNumber()),
                blankToNull(request.contactName()), blankToNull(request.contactPhone()),
                blankToNull(request.contactEmail()), blankToNull(request.memo())));
    }

    public Customer update(Long id, CustomerRequest request) {
        Customer customer = findById(id);
        if (request.name() != null) {
            String name = request.name().trim();
            if (!name.equals(customer.getName())) {
                requireUnusedName(name);
                customer.setName(name);
            }
        }
        if (request.businessNumber() != null) customer.setBusinessNumber(blankToNull(request.businessNumber()));
        if (request.contactName() != null) customer.setContactName(blankToNull(request.contactName()));
        if (request.contactPhone() != null) customer.setContactPhone(blankToNull(request.contactPhone()));
        if (request.contactEmail() != null) customer.setContactEmail(blankToNull(request.contactEmail()));
        if (request.memo() != null) customer.setMemo(blankToNull(request.memo()));
        return customer;
    }

    public void delete(Long id) {
        Customer customer = findById(id);
        if (projects.existsByCustomerId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "프로젝트가 연결된 고객사는 삭제할 수 없습니다. 먼저 프로젝트의 고객사를 바꿔 주세요.");
        }
        customers.delete(customer);
    }

    private void requireUnusedName(String name) {
        if (customers.existsByName(name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 있는 고객사 이름입니다: " + name);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
