import React from 'react';
import { useCustomers } from '../hooks/useCustomers';
import { useCustomerContext } from '../context/CustomerContext';
import CustomerRow from './CustomerRow';

export default function CustomerList({ pageSize = 10, title }) {
	const { customers, loading, error, reload } = useCustomers(pageSize);
	const { select } = useCustomerContext();

	function handleRefresh() {
		reload();
	}

	if (loading) {
		return <p>Loading…</p>;
	}

	return (
		<section>
			<h2>{title}</h2>
			<button onClick={handleRefresh}>Refresh</button>
			{error ? <p role="alert">{error}</p> : null}
			{customers.length > 0 && (
				<ul>
					{customers.map((customer) => (
						<CustomerRow
							key={customer.id}
							customer={customer}
							onSelect={() => select(customer)}
						/>
					))}
				</ul>
			)}
		</section>
	);
}
