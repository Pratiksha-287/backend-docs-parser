import React from 'react';
import { CustomerProvider } from './context/CustomerContext';
import CustomerList from './components/CustomerList';
import CustomerForm from './components/CustomerForm';

export default function App() {
	return (
		<CustomerProvider>
			<CustomerList pageSize={20} />
			<CustomerForm />
		</CustomerProvider>
	);
}
