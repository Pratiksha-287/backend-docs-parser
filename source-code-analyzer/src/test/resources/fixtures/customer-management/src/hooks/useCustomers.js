import { useCallback, useEffect, useState } from 'react';
import { getCustomers } from '../services/CustomerService';

export function useCustomers(pageSize) {
	const [customers, setCustomers] = useState([]);
	const [loading, setLoading] = useState(true);
	const [error, setError] = useState(null);

	const load = useCallback(async () => {
		setLoading(true);

		try {
			const items = await getCustomers(1, pageSize);

			setCustomers(items);
		}
		catch (e) {
			setError(e.message);
		}
		finally {
			setLoading(false);
		}
	}, [pageSize]);

	useEffect(() => {
		load();
	}, [load]);

	return { customers, loading, error, reload: load };
}
