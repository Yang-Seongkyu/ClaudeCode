package com.example.app.customer;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API for customers (고객사) and contracts (계약).
 *
 * <pre>
 * GET    /customers                    list all (by name)
 * POST   /customers                    create {"name", "businessNumber", "contactName", "contactPhone", "contactEmail", "memo"}
 * GET    /customers/{id}               get one
 * PATCH  /customers/{id}               update any field ("" clears an optional one)
 * DELETE /customers/{id}               delete (409 while projects point to it)
 * GET    /projects/{id}/contracts      contracts of a project
 * POST   /projects/{id}/contracts      add {"name", "kind": "INITIAL"|"CHANGE"|"WARRANTY", "parentContractId", "terminatedDate",
 *                                      "status": "NEGOTIATING"|"SIGNED"|"TERMINATED", "signedDate",
 *                                      "startDate", "endDate", "amount", "memo"}
 * GET    /contracts?customerId=&expiringWithinDays=30   all contracts, or one customer's, or signed ones ending soon
 * GET    /contracts/{id}               get one
 * PATCH  /contracts/{id}               update any field; "clearAmount" / "clearSignedDate": true remove those
 * DELETE /contracts/{id}               delete
 * </pre>
 *
 * A new SM contract term (재계약) is a new project, not another contract of the same project.
 * Saved contracts come back with "warnings" (see {@link ContractService}); "superseded" marks contracts
 * whose amount a later signed change replaces. Only NEGOTIATING contracts can be deleted.
 * Errors: 400 invalid input, 404 unknown id, 409 duplicate name, in use, no customer, or completed project.
 */
@RestController
public class CustomerController {

    private final CustomerService customers;
    private final ContractService contracts;

    public CustomerController(CustomerService customers, ContractService contracts) {
        this.customers = customers;
        this.contracts = contracts;
    }

    @GetMapping("/customers")
    public List<Customer> list() {
        return customers.findAll();
    }

    @GetMapping("/customers/{id}")
    public Customer get(@PathVariable Long id) {
        return customers.findById(id);
    }

    @PostMapping("/customers")
    @ResponseStatus(HttpStatus.CREATED)
    public Customer create(@Valid @RequestBody CustomerRequest request) {
        return customers.create(request);
    }

    @PatchMapping("/customers/{id}")
    public Customer update(@PathVariable Long id, @Valid @RequestBody CustomerRequest request) {
        return customers.update(id, request);
    }

    @DeleteMapping("/customers/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        customers.delete(id);
    }

    @GetMapping("/projects/{id}/contracts")
    public List<ContractResponse> contractsOfProject(@PathVariable Long id) {
        return contracts.ofProject(id);
    }

    @PostMapping("/projects/{id}/contracts")
    @ResponseStatus(HttpStatus.CREATED)
    public ContractResponse addContract(@PathVariable Long id, @Valid @RequestBody ContractRequest request) {
        return contracts.create(id, request);
    }

    @GetMapping("/contracts")
    public List<ContractResponse> searchContracts(@RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Integer expiringWithinDays) {
        return contracts.search(customerId, expiringWithinDays);
    }

    @GetMapping("/contracts/{id}")
    public ContractResponse getContract(@PathVariable Long id) {
        return contracts.get(id);
    }

    @PatchMapping("/contracts/{id}")
    public ContractResponse updateContract(@PathVariable Long id, @Valid @RequestBody ContractRequest request) {
        return contracts.update(id, request);
    }

    @DeleteMapping("/contracts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteContract(@PathVariable Long id) {
        contracts.delete(id);
    }
}
