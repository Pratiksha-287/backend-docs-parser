import React, { createContext, useContext, useState } from 'react';

const CustomerContext = createContext(null);

export function CustomerProvider({ children }) {
	const [selected, setSelected] = useState(null);

	const select = (customer) => setSelected(customer);

	return (
		<CustomerContext.Provider value={{ selected, select }}>
			{children}
		</CustomerContext.Provider>
	);
}

export const useCustomerContext = () => useContext(CustomerContext);
